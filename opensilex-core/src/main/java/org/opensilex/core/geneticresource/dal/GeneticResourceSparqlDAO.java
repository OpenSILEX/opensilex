//******************************************************************************
//                          GeneticResourceSparqlDAO.java
// OpenSILEX - Licence AGPL V3.0 - https://www.gnu.org/licenses/agpl-3.0.en.html
// Copyright © INRAE 2026.
//******************************************************************************
package org.opensilex.core.geneticresource.dal;

import org.apache.commons.collections4.CollectionUtils;
import org.apache.commons.collections4.trie.PatriciaTrie;
import org.apache.commons.lang3.StringUtils;
import org.apache.jena.arq.querybuilder.AskBuilder;
import org.apache.jena.arq.querybuilder.SelectBuilder;
import org.apache.jena.arq.querybuilder.WhereBuilder;
import org.apache.jena.graph.Node;
import org.apache.jena.graph.Triple;
import org.apache.jena.rdf.model.Property;
import org.apache.jena.sparql.core.Var;
import org.apache.jena.sparql.expr.Expr;
import org.apache.jena.sparql.lang.sparql_11.ParseException;
import org.apache.jena.sparql.syntax.ElementGroup;
import org.apache.jena.sparql.syntax.ElementOptional;
import org.apache.jena.vocabulary.DCTerms;
import org.apache.jena.vocabulary.RDF;
import org.apache.jena.vocabulary.RDFS;
import org.apache.jena.vocabulary.SKOS;
import org.opensilex.core.germplasmGroup.dal.GermplasmGroupDAO;
import org.opensilex.core.ontology.Oeso;
import org.opensilex.security.account.dal.AccountModel;
import org.opensilex.security.authentication.ForbiddenURIAccessException;
import org.opensilex.security.authentication.SecurityOntology;
import org.opensilex.server.exceptions.NotFoundURIException;
import org.opensilex.sparql.deserializer.SPARQLDeserializers;
import org.opensilex.sparql.deserializer.URIDeserializer;
import org.opensilex.sparql.exceptions.SPARQLException;
import org.opensilex.sparql.mapping.SPARQLListFetcher;
import org.opensilex.sparql.mapping.SparqlNoProxyFetcher;
import org.opensilex.sparql.model.SPARQLResourceModel;
import org.opensilex.sparql.service.SPARQLQueryHelper;
import org.opensilex.sparql.service.SPARQLService;
import org.opensilex.sparql.utils.Ontology;
import org.opensilex.utils.ListWithPagination;

import java.net.URI;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import static org.opensilex.sparql.service.SPARQLQueryHelper.makeVar;

/**
 * SPARQL part of the genetic resources
 * <p>
 * Access rule, as for the germplasms: an admin sees everything; another user sees the public resources,
 * the ones he published and the ones of his groups.
 */
public class GeneticResourceSparqlDAO {

    private final SPARQLService sparql;
    private final Node defaultGraph;

    public GeneticResourceSparqlDAO(SPARQLService sparql) {
        this.sparql = sparql;
        try {
            defaultGraph = sparql.getDefaultGraph(GeneticResourceModel.class);
        } catch (SPARQLException e) {
            throw new IllegalStateException("Unexpected error when retrieving the genetic resource graph", e);
        }
    }

    public void create(GeneticResourceModel model) throws Exception {
        sparql.create(model);
    }

    public void update(GeneticResourceModel model, AccountModel user) throws Exception {
        validateAccess(model.getUri(), user);
        sparql.update(model);
    }

    public void delete(URI uri, AccountModel user) throws Exception {
        validateAccess(uri, user);
        sparql.delete(GeneticResourceModel.class, uri);
    }

    /**
     * @param withNested also load the parents (URI, name and type of each one)
     */
    public GeneticResourceModel get(URI uri, AccountModel user, boolean withNested) throws Exception {
        validateAccess(uri, user);
        GeneticResourceModel resource = sparql.getByURI(GeneticResourceModel.class, uri, user.getLanguage());
        if (resource != null && withNested) {
            fetchParents(Collections.singletonList(resource), user.getLanguage());
        }
        return resource;
    }

    public ListWithPagination<GeneticResourceModel> search(GeneticResourceSearchFilter filter, boolean fetchNestedObjects) throws Exception {
        SparqlNoProxyFetcher<GeneticResourceModel> fetcher = new SparqlNoProxyFetcher<>(GeneticResourceModel.class, sparql);

        ListWithPagination<GeneticResourceModel> models = sparql.searchWithPagination(
                defaultGraph,
                GeneticResourceModel.class,
                filter.getLang(),
                (SelectBuilder select) -> {
                    appendRegexUriFilter(select, filter.getUri());
                    appendTypeFilter(select, filter.getType());
                    appendRegexLabelAndSynonymFilter(select, filter.getName());
                    appendRegexFilter(select, GeneticResourceModel.CODE_FIELD, filter.getCode());
                    appendEqualsFilter(select, GeneticResourceModel.TAXON_FIELD, filter.getTaxon());
                    appendKingdomFilter(select, filter.getKingdom());
                    appendItselfOrFieldFilter(select, GeneticResourceModel.VARIETY_FIELD, filter.getVariety());
                    appendItselfOrFieldFilter(select, GeneticResourceModel.ACCESSION_FIELD, filter.getAccession());
                    appendSourceFilter(select, filter.getSource());
                    appendRegexFilter(select, GeneticResourceModel.INSTITUTE_FIELD, filter.getInstitute());
                    appendProductionYearFilter(select, filter.getProductionYear());
                    appendUrisFilter(select, filter.getUris());
                    appendGroupFilter(select, filter.getGroup());
                    appendParentFilter(select, Oeso.hasParentGeneticResource, GeneticResourceModel.PARENT_VAR, filter.getParents(), true);
                    appendParentFilter(select, Oeso.hasParentGermplasmM, GeneticResourceModel.PARENT_M_VAR, filter.getParentsM(), false);
                    appendParentFilter(select, Oeso.hasParentGermplasmF, GeneticResourceModel.PARENT_F_VAR, filter.getParentsF(), false);
                    appendPublicFilter(select, filter.getIsPublic());
                    appendExperimentFilter(select, filter.getExperiment());
                    appendUserFilter(select, filter.getUser());
                },
                Collections.emptyMap(),
                result -> fetcher.getInstance(result, filter.getLang()),
                filter.getOrderByList(),
                filter.getPage(),
                filter.getPageSize()
        );

        if (fetchNestedObjects) {
            fetchParents(models.getList(), filter.getLang());
        }
        new SPARQLListFetcher<>(sparql, GeneticResourceModel.class, defaultGraph,
                List.of(GeneticResourceModel.SYNONYM_FIELD, GeneticResourceModel.SOURCE_FIELD), models.getList()).updateModels();
        return models;
    }

    public int countInGroup(URI group, String lang) throws Exception {
        return sparql.count(defaultGraph, GeneticResourceModel.class, lang, (SelectBuilder select) -> appendGroupFilter(select, group), null);
    }

    /**
     * @return true if the type is GeneticResource or one of its sub-classes (custom types included)
     */
    public boolean isGeneticResourceType(URI rdfType) throws SPARQLException {
        return sparql.executeAskQuery(new AskBuilder()
                .addWhere(SPARQLDeserializers.nodeURI(rdfType), Ontology.subClassAny, Oeso.GeneticResource));
    }

    /**
     * @param resources genetic resources
     * @return the taxon of each resource that has one, by formatted URI (one query)
     */
    public Map<URI, URI> getTaxa(Collection<URI> resources) throws SPARQLException {
        Map<URI, URI> taxa = new HashMap<>();
        if (CollectionUtils.isEmpty(resources)) {
            return taxa;
        }
        Var resource = makeVar("resource");
        Var taxon = makeVar("taxon");
        SelectBuilder select = new SelectBuilder()
                .addVar(resource)
                .addVar(taxon)
                .addGraph(defaultGraph, resource, Oeso.hasTaxon, taxon);
        SPARQLQueryHelper.appendValueStream(select, resource, resources.stream().map(SPARQLDeserializers::nodeURI));
        sparql.executeSelectQuery(select, result -> taxa.put(
                SPARQLDeserializers.formatURI(URI.create(result.getStringValue(resource.getVarName()))),
                URI.create(result.getStringValue(taxon.getVarName()))));
        return taxa;
    }

    /**
     * @return true if another resource derives from this one (fromGeneticResource and its sub-properties, the parents
     * included), if it has parents, or if a scientific object cites it: such a resource cannot be deleted.
     */
    public boolean isLinkedToSth(URI uri) throws SPARQLException {
        Node resource = SPARQLDeserializers.nodeURI(uri);
        Var predicate = makeVar("p");
        return sparql.executeAskQuery(new AskBuilder()
                .addWhere(makeVar("s"), predicate, resource)
                .addWhere(predicate, Ontology.subPropertyAny, Oeso.fromGeneticResource)
                .addUnion(new WhereBuilder()
                        .addWhere(resource, predicate, makeVar("o"))
                        .addWhere(predicate, Ontology.subPropertyAny, Oeso.hasParentGeneticResource))
                // a scientific object (in any graph) cites it
                .addUnion(new WhereBuilder()
                        .addWhere(makeVar("so"), Oeso.hasGeneticResource, resource)));
    }

    /**
     * @throws NotFoundURIException if the URI is not a genetic resource
     * @throws ForbiddenURIAccessException if the user cannot see it
     */
    public void validateAccess(URI uri, AccountModel user) throws Exception {
        if (!sparql.uriExists(GeneticResourceModel.class, uri)) {
            throw new NotFoundURIException("Genetic resource URI not found: ", uri);
        }
        if (user.isAdmin()) {
            return;
        }
        AskBuilder ask = sparql.getUriExistsQuery(GeneticResourceModel.class, uri);
        ask.addFilter(accessExpression(ask.getWhereHandler().getClause(), SPARQLDeserializers.nodeURI(uri), user,
                (triple) -> ask.addOptional(triple)));
        if (!sparql.executeAskQuery(ask)) {
            throw new ForbiddenURIAccessException(uri);
        }
    }

    // ------------------------------------------------------------------ nested parents

    private void fetchParents(List<GeneticResourceModel> models, String lang) throws SPARQLException, ParseException {
        fetchRelation(models, lang, Oeso.hasParentGermplasmM, model -> model.setParentsM(new LinkedList<>()));
        fetchRelation(models, lang, Oeso.hasParentGermplasmF, model -> model.setParentsF(new LinkedList<>()));
        fetchRelation(models, lang, Oeso.hasParentGeneticResource, model -> model.setParents(new LinkedList<>()));
    }

    private void fetchRelation(List<GeneticResourceModel> models, String lang, Property predicate,
                               Consumer<GeneticResourceModel> setEmptyList) throws SPARQLException, ParseException {
        if (models.isEmpty()) {
            return;
        }
        Map<String, Integer> indexes = new PatriciaTrie<>();
        for (int i = 0; i < models.size(); i++) {
            indexes.put(URIDeserializer.formatURIAsStr(models.get(i).getUri().toString()), i);
            setEmptyList.accept(models.get(i));
        }
        GermplasmGroupDAO.createManyToManySPARQLRequest(
                defaultGraph,
                defaultGraph,
                models.stream().map(SPARQLResourceModel::getUri),
                data -> {
                    GeneticResourceModel container = models.get(indexes.get(data.subjectUri));
                    GeneticResourceModel nested = GeneticResourceModel.fromSPARQLNamedResourceModel(data.nestedModel);
                    if (predicate.equals(Oeso.hasParentGermplasmM)) {
                        container.getParentsM().add(nested);
                    } else if (predicate.equals(Oeso.hasParentGermplasmF)) {
                        container.getParentsF().add(nested);
                    } else {
                        container.getParents().add(nested);
                    }
                },
                predicate,
                Oeso.GeneticResource,
                models.size(),
                sparql,
                lang
        );
    }

    // ------------------------------------------------------------------ filters

    /**
     * Access: public, published by the user, or in one of the user's groups. Nothing for an admin.
     */
    public static void appendUserFilter(SelectBuilder select, AccountModel user) throws Exception {
        if (user == null || user.isAdmin()) {
            return;
        }
        select.addFilter(accessExpression(select.getWhereHandler().getClause(), makeVar(SPARQLResourceModel.URI_FIELD), user,
                (triple) -> select.addOptional(triple)));
    }

    /**
     * Adds the optional patterns of the access rule and returns its expression.
     */
    private static Expr accessExpression(ElementGroup clause, Node resource, AccountModel user, Consumer<Triple> addOptional) throws Exception {
        Var groupVar = makeVar("_accessGroup");
        Var userProfileVar = makeVar("_accessUserProfile");
        Var userVar = makeVar("_accessUser");
        Var isPublicVar = makeVar("_accessIsPublic");
        Var publisherVar = makeVar("_accessPublisher");
        Node userNode = SPARQLDeserializers.nodeURI(user.getUri());

        ElementGroup inGroup = new ElementGroup();
        inGroup.addTriplePattern(Triple.create(resource, SecurityOntology.hasGroup.asNode(), groupVar));
        inGroup.addTriplePattern(Triple.create(groupVar, SecurityOntology.hasUserProfile.asNode(), userProfileVar));
        inGroup.addTriplePattern(Triple.create(userProfileVar, SecurityOntology.hasUser.asNode(), userVar));
        clause.addElement(new ElementOptional(inGroup));
        addOptional.accept(Triple.create(resource, Oeso.isPublic.asNode(), isPublicVar));
        addOptional.accept(Triple.create(resource, DCTerms.publisher.asNode(), publisherVar));

        return SPARQLQueryHelper.or(
                SPARQLQueryHelper.eq(userVar, userNode),
                SPARQLQueryHelper.eq(isPublicVar, Boolean.TRUE),
                SPARQLQueryHelper.eq(publisherVar, userNode));
    }

    private static void appendRegexUriFilter(SelectBuilder select, String uri) {
        if (StringUtils.isNotEmpty(uri)) {
            select.addFilter(SPARQLQueryHelper.regexFilterOnURI(SPARQLResourceModel.URI_FIELD, SPARQLDeserializers.getExpandedURI(uri), "i"));
        }
    }

    /** The type or one of its sub-classes. */
    private static void appendTypeFilter(SelectBuilder select, URI type) {
        if (type != null) {
            select.addWhere(makeVar(SPARQLResourceModel.TYPE_FIELD), Ontology.subClassAny, SPARQLDeserializers.nodeURI(type));
        }
    }

    private static void appendRegexLabelAndSynonymFilter(SelectBuilder select, String name) {
        if (StringUtils.isNotEmpty(name)) {
            select.addOptional(Triple.create(
                    makeVar(SPARQLResourceModel.URI_FIELD), SKOS.altLabel.asNode(), makeVar(GeneticResourceModel.SYNONYM_FIELD)));
            select.addFilter(SPARQLQueryHelper.or(
                    SPARQLQueryHelper.regexFilter(GeneticResourceModel.LABEL_FIELD, name),
                    SPARQLQueryHelper.regexFilter(GeneticResourceModel.SYNONYM_FIELD, name)));
        }
    }

    private static void appendRegexFilter(SelectBuilder select, String field, String regex) {
        if (StringUtils.isNotEmpty(regex)) {
            select.addFilter(SPARQLQueryHelper.regexFilter(field, regex));
        }
    }

    private static void appendEqualsFilter(SelectBuilder select, String field, URI value) {
        if (value != null) {
            select.addFilter(SPARQLQueryHelper.eq(field, SPARQLDeserializers.nodeURI(value)));
        }
    }

    /** The resource itself or the resources linked to it (for example a variety and its accessions). */
    private static void appendItselfOrFieldFilter(SelectBuilder select, String field, URI value) {
        if (value != null) {
            Node node = SPARQLDeserializers.nodeURI(value);
            select.addFilter(SPARQLQueryHelper.or(
                    SPARQLQueryHelper.eq(field, node),
                    SPARQLQueryHelper.eq(SPARQLResourceModel.URI_FIELD, node)));
        }
    }

    private static void appendKingdomFilter(SelectBuilder select, URI kingdom) {
        if (kingdom != null) {
            Var taxonVar = makeVar("_kingdomTaxon");
            select.addWhere(makeVar(SPARQLResourceModel.URI_FIELD), Oeso.hasTaxon, taxonVar);
            select.addWhere(taxonVar, Oeso.belongsTo, SPARQLDeserializers.nodeURI(kingdom));
        }
    }

    /** Resources derived from the source: fromGeneticResource and its sub-properties. */
    private static void appendSourceFilter(SelectBuilder select, URI source) {
        if (source != null) {
            Var predicate = makeVar("_sourcePredicate");
            select.addWhere(makeVar(SPARQLResourceModel.URI_FIELD), predicate, SPARQLDeserializers.nodeURI(source));
            select.addWhere(predicate, Ontology.subPropertyAny, Oeso.fromGeneticResource);
        }
    }

    private static void appendProductionYearFilter(SelectBuilder select, Integer productionYear) throws Exception {
        if (productionYear != null) {
            select.addFilter(SPARQLQueryHelper.eq(GeneticResourceModel.PRODUCTION_YEAR_FIELD, productionYear));
        }
    }

    private static void appendUrisFilter(SelectBuilder select, Collection<URI> uris) {
        if (CollectionUtils.isNotEmpty(uris)) {
            select.addFilter(SPARQLQueryHelper.inURIFilter(SPARQLResourceModel.URI_FIELD, uris));
        }
    }

    private static void appendGroupFilter(SelectBuilder select, URI group) {
        if (group != null) {
            select.addWhere(SPARQLDeserializers.nodeURI(group), RDFS.member, makeVar(SPARQLResourceModel.URI_FIELD));
        }
    }

    /**
     * @param withSubProperties for hasParentGeneticResource: also the male and female parents
     */
    private static void appendParentFilter(SelectBuilder select, Property property, String varName, List<URI> parents, boolean withSubProperties) {
        if (CollectionUtils.isEmpty(parents)) {
            return;
        }
        Var parentVar = makeVar(varName);
        if (withSubProperties) {
            Var predicate = makeVar("_" + varName + "Predicate");
            select.addWhere(makeVar(SPARQLResourceModel.URI_FIELD), predicate, parentVar);
            select.addWhere(predicate, Ontology.subPropertyAny, property);
        } else {
            select.addWhere(makeVar(SPARQLResourceModel.URI_FIELD), property, parentVar);
        }
        select.addFilter(SPARQLQueryHelper.inURIFilter(varName, parents));
    }

    private static void appendPublicFilter(SelectBuilder select, Boolean isPublic) throws Exception {
        if (isPublic != null) {
            select.addFilter(SPARQLQueryHelper.eq(GeneticResourceModel.IS_PUBLIC_FIELD, isPublic));
        }
    }

    /** Resources linked (hasGeneticResource) to a scientific object of the experiment. */
    private static void appendExperimentFilter(SelectBuilder select, URI experiment) {
        if (experiment != null) {
            Var scientificObject = makeVar("_scientificObject");
            Var scientificObjectType = makeVar("_scientificObjectType");
            WhereBuilder inExperiment = new WhereBuilder()
                    .addWhere(scientificObject, RDF.type.asNode(), scientificObjectType)
                    .addWhere(scientificObject, Oeso.hasGeneticResource.asNode(), makeVar(SPARQLResourceModel.URI_FIELD));
            select.addGraph(SPARQLDeserializers.nodeURI(experiment), inExperiment);
            select.addWhere(scientificObjectType, Ontology.subClassAny, Oeso.ScientificObject.asNode());
        }
    }
}
