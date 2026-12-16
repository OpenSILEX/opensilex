//******************************************************************************
//                          GeneticResourceShaclValidator.java
// OpenSILEX - Licence AGPL V3.0 - https://www.gnu.org/licenses/agpl-3.0.en.html
// Copyright © INRAE 2026.
//******************************************************************************
package org.opensilex.core.geneticresource.bll.validation;

import org.apache.jena.arq.querybuilder.SelectBuilder;
import org.apache.jena.arq.querybuilder.WhereBuilder;
import org.apache.jena.graph.Node;
import org.apache.jena.sparql.core.Var;
import org.eclipse.rdf4j.model.IRI;
import org.eclipse.rdf4j.model.Literal;
import org.eclipse.rdf4j.model.Model;
import org.eclipse.rdf4j.model.Resource;
import org.eclipse.rdf4j.model.Value;
import org.eclipse.rdf4j.model.ValueFactory;
import org.eclipse.rdf4j.model.impl.LinkedHashModel;
import org.eclipse.rdf4j.model.impl.SimpleValueFactory;
import org.eclipse.rdf4j.model.util.Models;
import org.eclipse.rdf4j.model.vocabulary.RDF;
import org.eclipse.rdf4j.model.vocabulary.RDF4J;
import org.eclipse.rdf4j.model.vocabulary.RDFS;
import org.eclipse.rdf4j.model.vocabulary.SHACL;
import org.eclipse.rdf4j.repository.RepositoryConnection;
import org.eclipse.rdf4j.repository.RepositoryException;
import org.eclipse.rdf4j.repository.sail.SailRepository;
import org.eclipse.rdf4j.rio.RDFFormat;
import org.eclipse.rdf4j.rio.Rio;
import org.eclipse.rdf4j.sail.memory.MemoryStore;
import org.eclipse.rdf4j.sail.shacl.ShaclSail;
import org.eclipse.rdf4j.sail.shacl.ShaclSailValidationException;
import org.opensilex.core.ontology.Oeso;
import org.opensilex.sparql.deserializer.SPARQLDeserializers;
import org.opensilex.sparql.service.SPARQLQueryHelper;
import org.opensilex.sparql.service.SPARQLService;
import org.opensilex.sparql.utils.Ontology;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.URI;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import static org.opensilex.sparql.service.SPARQLQueryHelper.makeVar;

/**
 * Checks the biological rules of genetic resources, written as SHACL shapes in {@link #SHAPES_RESOURCE}.
 * <p>
 * The caller describes the resources to write in RDF (type, name, taxon, links to the resources they derive from).
 * The validator adds what the rules need from the triplestore, then runs the shapes in a temporary in-memory store:
 * <ul>
 *     <li>the class hierarchy under GeneticResource and Taxon (custom types included), read again at each call;</li>
 *     <li>the type and taxon of the stored resources the new ones derive from;</li>
 *     <li>the rank (species, genus) and kingdom of every taxon used.</li>
 * </ul>
 * Nothing is written in the triplestore.
 */
public class GeneticResourceShaclValidator {

    public static final String SHAPES_RESOURCE = "shacl/genetic-resource-shapes.ttl";

    private static final ValueFactory VF = SimpleValueFactory.getInstance();
    private static final Model SHAPES = loadShapes();

    private static final IRI HAS_TAXON = VF.createIRI(Oeso.hasTaxon.getURI());
    private static final IRI BELONGS_TO = VF.createIRI(Oeso.belongsTo.getURI());

    /** The links to another resource: their target is read from the triplestore when it is not in the batch. */
    private static final Set<IRI> DERIVATION_PROPERTIES = Set.of(
            VF.createIRI(Oeso.fromGeneticResource.getURI()),
            VF.createIRI(Oeso.fromVariety.getURI()),
            VF.createIRI(Oeso.fromAccession.getURI()),
            VF.createIRI(Oeso.hasParentGeneticResource.getURI()),
            VF.createIRI(Oeso.hasParentGermplasmM.getURI()),
            VF.createIRI(Oeso.hasParentGermplasmF.getURI())
    );

    /** What the rules need to know about a stored resource or a taxon. */
    private static final List<URI> CONTEXT_PROPERTIES = List.of(
            URI.create(RDF.TYPE.stringValue()),
            URI.create(Oeso.hasTaxon.getURI()),
            URI.create(Oeso.belongsTo.getURI())
    );

    private final SPARQLService sparql;
    private final String lang;

    /**
     * @param lang language of the returned messages, en by default
     */
    public GeneticResourceShaclValidator(SPARQLService sparql, String lang) {
        this.sparql = sparql;
        this.lang = lang;
    }

    /**
     * @param resources the resources to create or update, described in RDF. Every resource has an IRI, a temporary one
     *                  for a creation without URI.
     * @return the violation messages of each invalid resource of the batch; an empty map if all are valid.
     * Violations of the stored resources read for the context are ignored: they do not block this batch.
     */
    public Map<Resource, List<String>> validate(Model resources) throws Exception {
        if (resources.isEmpty()) {
            return Map.of();
        }
        Set<Resource> batch = resources.subjects();
        Model data = new LinkedHashModel(resources);
        data.addAll(readClassHierarchy());
        addContext(data, batch);
        return run(data, batch);
    }


    /**
     * Adds the type, taxon and kingdom of the resources and taxa cited by the batch. Two rounds are enough:
     * the cited resources and taxa, then the taxa of the cited resources.
     */
    private void addContext(Model data, Set<Resource> batch) throws Exception {
        Set<IRI> described = new HashSet<>();
        for (int round = 0; round < 2; round++) {
            Set<IRI> cited = new HashSet<>();
            for (IRI property : DERIVATION_PROPERTIES) {
                addIris(cited, data.filter(null, property, null).objects());
            }
            addIris(cited, data.filter(null, HAS_TAXON, null).objects());
            cited.removeAll(batch);
            cited.removeAll(described);
            if (cited.isEmpty()) {
                return;
            }
            data.addAll(describe(cited));
            described.addAll(cited);
        }
    }

    private static void addIris(Set<IRI> target, Collection<Value> values) {
        values.stream().filter(Value::isIRI).map(IRI.class::cast).forEach(target::add);
    }

    /**
     * SELECT ?s ?p ?o WHERE { GRAPH ?g { ?s ?p ?o } FILTER(?s IN (...) && ?p IN (rdf:type, hasTaxon, belongsTo)) }
     */
    private Model describe(Set<IRI> nodes) throws Exception {
        Var s = makeVar("s");
        Var p = makeVar("p");
        Var o = makeVar("o");
        SelectBuilder select = new SelectBuilder().setDistinct(true).addVar(s).addVar(p).addVar(o);
        select.addGraph(makeVar("g"), new WhereBuilder().addWhere(s, p, o));
        select.addFilter(SPARQLQueryHelper.inURIFilter(s, nodes.stream().map(n -> URI.create(n.stringValue())).collect(Collectors.toList())));
        select.addFilter(SPARQLQueryHelper.inURIFilter(p, CONTEXT_PROPERTIES));

        Model model = new LinkedHashModel();
        sparql.executeSelectQuery(select, result -> {
            if (result.isURI("o")) {
                model.add(iri(result.getStringValue("s")), iri(result.getStringValue("p")), iri(result.getStringValue("o")));
            }
        });
        return model;
    }

    /**
     * The rdfs:subClassOf links under GeneticResource and Taxon, so that the shapes also apply to sub-types,
     * custom types included. Read at each call: a type added to the ontology is taken into account at once.
     */
    private Model readClassHierarchy() throws Exception {
        Var c = makeVar("c");
        Var parent = makeVar("parent");
        Var root = makeVar("root");
        SelectBuilder select = new SelectBuilder().setDistinct(true).addVar(c).addVar(parent);
        select.addGraph(makeVar("g"), new WhereBuilder().addWhere(c, org.apache.jena.vocabulary.RDFS.subClassOf, parent));
        select.addWhere(parent, Ontology.subClassAny, root);
        select.addWhereValueVar(root, (Object[]) new Node[]{Oeso.GeneticResource.asNode(), Oeso.Taxon.asNode()});

        Model model = new LinkedHashModel();
        sparql.executeSelectQuery(select, result -> {
            if (result.isURI("c") && result.isURI("parent")) {
                model.add(iri(result.getStringValue("c")), RDFS.SUBCLASSOF, iri(result.getStringValue("parent")));
            }
        });
        return model;
    }



    private Map<Resource, List<String>> run(Model data, Set<Resource> batch) {
        SailRepository repository = new SailRepository(new ShaclSail(new MemoryStore()));
        try (RepositoryConnection connection = repository.getConnection()) {
            connection.begin();
            connection.add(SHAPES, RDF4J.SHACL_SHAPE_GRAPH);
            connection.commit();

            connection.begin();
            connection.add(data);
            try {
                connection.commit();
                return Map.of();
            } catch (RepositoryException e) {
                connection.rollback();
                if (e.getCause() instanceof ShaclSailValidationException validation) {
                    return readReport(validation.validationReportAsModel(), batch);
                }
                throw e;
            }
        } finally {
            repository.shutDown();
        }
    }

    private Map<Resource, List<String>> readReport(Model report, Set<Resource> batch) {
        Map<Resource, List<String>> messages = new LinkedHashMap<>();
        for (Resource result : report.filter(null, RDF.TYPE, SHACL.VALIDATION_RESULT).subjects()) {
            Optional<Resource> focus = Models.objectResource(report.filter(result, SHACL.FOCUS_NODE, null));
            if (focus.isEmpty() || !batch.contains(focus.get())) {
                continue;
            }
            String message = pickMessage(report.filter(result, SHACL.RESULT_MESSAGE, null).objects())
                    .orElseGet(() -> "SHACL constraint violated: " + Models.object(
                            report.filter(result, SHACL.SOURCE_CONSTRAINT_COMPONENT, null)).map(Value::stringValue).orElse("?"));
            List<String> list = messages.computeIfAbsent(focus.get(), k -> new ArrayList<>());
            if (!list.contains(message)) {
                list.add(message);
            }
        }
        return messages;
    }

    /**
     * @return the message in the user language, else in English, else the first one
     */
    private Optional<String> pickMessage(Collection<Value> values) {
        List<Literal> literals = values.stream().filter(Value::isLiteral).map(Literal.class::cast).toList();
        return literals.stream().filter(l -> lang != null && lang.equalsIgnoreCase(l.getLanguage().orElse(""))).findFirst()
                .or(() -> literals.stream().filter(l -> "en".equalsIgnoreCase(l.getLanguage().orElse(""))).findFirst())
                .or(() -> literals.stream().findFirst())
                .map(Literal::getLabel);
    }



    private static Model loadShapes() {
        try (InputStream in = GeneticResourceShaclValidator.class.getClassLoader().getResourceAsStream(SHAPES_RESOURCE)) {
            if (in == null) {
                throw new IllegalStateException("SHACL shapes not found in classpath: " + SHAPES_RESOURCE);
            }
            return Rio.parse(in, "", RDFFormat.TURTLE);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static IRI iri(String uri) {
        return VF.createIRI(SPARQLDeserializers.getExpandedURI(uri));
    }
}
