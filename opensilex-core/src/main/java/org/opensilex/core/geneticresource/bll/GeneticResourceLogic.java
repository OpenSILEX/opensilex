//******************************************************************************
//                          GeneticResourceLogic.java
// OpenSILEX - Licence AGPL V3.0 - https://www.gnu.org/licenses/agpl-3.0.en.html
// Copyright © INRAE 2026.
//******************************************************************************
package org.opensilex.core.geneticresource.bll;

import org.eclipse.rdf4j.model.IRI;
import org.eclipse.rdf4j.model.Model;
import org.eclipse.rdf4j.model.Resource;
import org.eclipse.rdf4j.model.ValueFactory;
import org.eclipse.rdf4j.model.impl.LinkedHashModel;
import org.eclipse.rdf4j.model.impl.SimpleValueFactory;
import org.eclipse.rdf4j.model.vocabulary.RDF;
import org.eclipse.rdf4j.model.vocabulary.RDFS;
import org.opensilex.core.geneticresource.bll.validation.GeneticResourceShaclValidator;
import org.opensilex.core.geneticresource.dal.GeneticResourceDAO;
import org.opensilex.core.geneticresource.dal.GeneticResourceModel;
import org.opensilex.core.geneticresource.dal.GeneticResourceSearchFilter;
import org.opensilex.core.ontology.Oeso;
import org.opensilex.core.taxon.dal.TaxonModel;
import org.opensilex.nosql.mongodb.service.v2.MongoDBServiceV2;
import org.opensilex.security.account.dal.AccountModel;
import org.opensilex.security.group.dal.GroupDAO;
import org.opensilex.server.exceptions.BadRequestException;
import org.opensilex.server.exceptions.NotFoundURIException;
import org.opensilex.server.exceptions.multipleError.MultipleCreateUpdateErrorObject;
import org.opensilex.server.exceptions.multipleError.MultipleErrorListException;
import org.opensilex.server.exceptions.multipleError.MultipleErrorObjectList;
import org.opensilex.sparql.deserializer.SPARQLDeserializers;
import org.opensilex.sparql.deserializer.URIDeserializer;
import org.opensilex.sparql.model.SPARQLResourceModel;
import org.opensilex.sparql.service.SPARQLService;
import org.opensilex.utils.ListWithPagination;

import java.net.URI;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * @author efernandez
 * Business rules of the genetic resources, every kingdom included.
 * <p>
 * Before writing, two kinds of checks run on the whole batch, and every error is returned at once (one list per resource):
 * <ol>
 *     <li>technical checks, in Java: URI formats, URI already used, access rights, known type,
 *     taxon and linked resources that exist;</li>
 *     <li>biological rules, in SHACL ({@link GeneticResourceShaclValidator}): taxon rank and kingdom by type,
 *     same taxon as the source, sources allowed by type...</li>
 * </ol>
 * The SHACL rules run only when the technical checks pass: their messages would be misleading on unknown URIs.
 */
public class GeneticResourceLogic {

    /** Prefix of the temporary IRI given to a resource created without URI, for the SHACL validation only. */
    static final String TEMPORARY_IRI_PREFIX = "urn:opensilex:new-genetic-resource:";

    private static final ValueFactory VF = SimpleValueFactory.getInstance();

    private final GeneticResourceDAO dao;
    private final SPARQLService sparql;
    private final AccountModel currentUser;

    public GeneticResourceLogic(SPARQLService sparql, MongoDBServiceV2 nosql, AccountModel currentUser) {
        this(new GeneticResourceDAO(sparql, nosql), sparql, currentUser);
    }

    /**
     * For the tests (DAO mock).
     */
    public GeneticResourceLogic(GeneticResourceDAO dao, SPARQLService sparql, AccountModel currentUser) {
        this.dao = dao;
        this.sparql = sparql;
        this.currentUser = currentUser;
    }

    

    public GeneticResourceModel create(GeneticResourceModel model) throws Exception {
        throwIfErrors(checkBeforeCreateOrUpdate(List.of(model), false), "creating");
        model.setPublisher(currentUser.getUri());
        return dao.create(model);
    }

    public GeneticResourceModel update(GeneticResourceModel model) throws Exception {
        if (model.getUri() == null) {
            throw new BadRequestException("Genetic resource URI cannot be null for update.");
        }
        if (getExistingUris(List.of(model.getUri())).isEmpty()) {
            throw new NotFoundURIException("Genetic resource URI not found: ", model.getUri());
        }
        throwIfErrors(checkBeforeCreateOrUpdate(List.of(model), true), "updating");
        return dao.update(model, currentUser);
    }

    /**
     * Creates the new resources and updates the existing ones (CSV import). 
     */
    public List<GeneticResourceModel> upsert(List<GeneticResourceModel> models) throws Exception {
        Collection<URI> existingUris = getExistingUris(models.stream().map(SPARQLResourceModel::getUri).toList());
        List<GeneticResourceModel> toUpdate = new ArrayList<>();
        List<GeneticResourceModel> toCreate = new ArrayList<>();
        for (GeneticResourceModel model : models) {
            if (model.getUri() != null && SPARQLDeserializers.containsURI(existingUris, model.getUri())) {
                toUpdate.add(model);
            } else {
                toCreate.add(model);
            }
        }

        MultipleErrorObjectList<MultipleCreateUpdateErrorObject, GeneticResourceModel> errors = checkBeforeCreateOrUpdate(models, true);
        if (errors.hasErrors()) {
            Set<GeneticResourceModel> updates = Collections.newSetFromMap(new IdentityHashMap<>());
            updates.addAll(toUpdate);
            errors.getModelsWithErrorsAsObjects().forEach((model, error) -> {
                if (updates.contains(model)) {
                    error.SetIsUpdate(true);
                }
            });
            throw new MultipleErrorListException("getting errors while upserting genetic resources", errors);
        }

        models.forEach(model -> model.setPublisher(currentUser.getUri()));
        List<GeneticResourceModel> result = new ArrayList<>(dao.createListWithoutUriExistsCheck(toCreate));
        result.addAll(dao.updateList(toUpdate));
        return result;
    }

    public void delete(URI uri) throws Exception {
        if (dao.get(uri, currentUser, false) == null) {
            throw new NotFoundURIException("Genetic resource URI not found: ", uri);
        }
        if (dao.isLinkedToSth(uri)) {
            throw new BadRequestException(String.format(
                    "Genetic resource '%s' cannot be deleted: another genetic resource derives from it, or it has parents.", uri));
        }
        dao.delete(uri, currentUser);
    }

    

    public GeneticResourceModel get(URI uri, boolean withNested) throws Exception {
        return dao.get(uri, currentUser, withNested);
    }

    /**
     * The search is always restricted to what the current user can see.
     */
    public ListWithPagination<GeneticResourceModel> search(GeneticResourceSearchFilter filter,
                                                           boolean fetchMetadata,
                                                           boolean fetchNestedObjects) throws Exception {
        filter.setUser(currentUser);
        return dao.search(filter, fetchMetadata, fetchNestedObjects);
    }

    public Set<String> getDistinctAttributes() throws Exception {
        return dao.getDistinctAttributes(currentUser, new GroupDAO(sparql).getUserGroups(currentUser.getUri()));
    }

    public Set<String> getDistinctAttributeValues(String attribute, String attributeValue, int page, int pageSize) {
        return dao.getDistinctAttributeValues(attribute, attributeValue, page, pageSize);
    }

    /**
     * @return the existing genetic resources among the URIs; null or invalid URIs are ignored
     */
    public Collection<URI> getExistingUris(List<URI> uris) throws Exception {
        List<URI> validUris = uris.stream()
                .filter(uri -> uri != null && !uri.toString().isBlank() && URIDeserializer.validateURI(uri.toString()))
                .toList();
        return validUris.isEmpty() ? List.of() : dao.checkExistence(validUris);
    }

  

    /**
     * Runs every check on the batch.
     *
     * @param update true to accept existing URIs (update or upsert); false refuses them
     * @return the errors of each resource; empty if the batch can be written
     */
    public MultipleErrorObjectList<MultipleCreateUpdateErrorObject, GeneticResourceModel> checkBeforeCreateOrUpdate(
            List<GeneticResourceModel> models, boolean update) throws Exception {
        MultipleErrorObjectList<MultipleCreateUpdateErrorObject, GeneticResourceModel> errors =
                new MultipleErrorObjectList<>("genetic resources errors", models, MultipleCreateUpdateErrorObject::new);

        checkFormats(models, errors);
        if (!update) {
            checkUrisAreFree(models, errors);
        }
        checkUserAccess(models, errors);
        checkTypes(models, errors);
        checkTaxaExist(models, errors);
        checkLinkedResourcesExist(models, errors);

        if (!errors.hasErrors()) {
            checkBiologicalRules(models, errors);
        }
        return errors;
    }

    private static void checkFormats(List<GeneticResourceModel> models,
            MultipleErrorObjectList<MultipleCreateUpdateErrorObject, GeneticResourceModel> errors) {
        for (GeneticResourceModel model : models) {
            if (model.getUri() != null && !URIDeserializer.validateURI(model.getUri().toString())) {
                errors.addError(model, "Invalid URI format: " + model.getUri());
            }
            if (model.getType() == null) {
                errors.addError(model, "Genetic resource type is mandatory");
            } else if (!URIDeserializer.validateURI(model.getType().toString())) {
                errors.addError(model, "Invalid type URI format: " + model.getType());
            }
            if (model.getWebsite() != null && !URIDeserializer.validateURI(model.getWebsite().toString())) {
                errors.addError(model, "Invalid URI format for website: " + model.getWebsite());
            }
        }
    }

    private void checkUrisAreFree(List<GeneticResourceModel> models,
            MultipleErrorObjectList<MultipleCreateUpdateErrorObject, GeneticResourceModel> errors) throws Exception {
        Collection<URI> existing = getExistingUris(models.stream().map(SPARQLResourceModel::getUri).toList());
        for (GeneticResourceModel model : models) {
            if (model.getUri() != null && SPARQLDeserializers.containsURI(existing, model.getUri())) {
                errors.addError(model, "Genetic resource URI already exists, it cannot be created again.");
            }
        }
    }

    private void checkUserAccess(List<GeneticResourceModel> models,
            MultipleErrorObjectList<MultipleCreateUpdateErrorObject, GeneticResourceModel> errors) throws Exception {
        Map<URI, GeneticResourceModel> byUri = models.stream()
                .filter(model -> model.getUri() != null && URIDeserializer.validateURI(model.getUri().toString()))
                .collect(Collectors.toMap(model -> SPARQLDeserializers.formatURI(model.getUri()), Function.identity(), (a, b) -> a));
        if (byUri.isEmpty()) {
            return;
        }
        for (URI forbidden : dao.getUnauthorizedResources(byUri.keySet(), currentUser)) {
            errors.addError(byUri.get(forbidden), "URI already exists and corresponds to a private resource.");
        }
    }

    /**
     * The type must be GeneticResource or one of its sub-classes: a taxon type (Species, Genus...) is refused.
     */
    private void checkTypes(List<GeneticResourceModel> models,
            MultipleErrorObjectList<MultipleCreateUpdateErrorObject, GeneticResourceModel> errors) throws Exception {
        Map<URI, Boolean> isGeneticResourceType = new HashMap<>();
        for (GeneticResourceModel model : models) {
            URI type = model.getType();
            if (type == null || !URIDeserializer.validateURI(type.toString())) {
                continue;
            }
            Boolean known = isGeneticResourceType.get(type);
            if (known == null) {
                known = dao.isGeneticResourceType(type);
                isGeneticResourceType.put(type, known);
            }
            if (!known) {
                errors.addError(model, type + " is not a genetic resource type");
            }
        }
    }

    private void checkTaxaExist(List<GeneticResourceModel> models,
            MultipleErrorObjectList<MultipleCreateUpdateErrorObject, GeneticResourceModel> errors) throws Exception {
        List<URI> taxa = models.stream()
                .map(GeneticResourceModel::getTaxon)
                .filter(Objects::nonNull)
                .map(SPARQLResourceModel::getUri)
                .filter(uri -> uri != null && URIDeserializer.validateURI(uri.toString()))
                .distinct()
                .toList();
        Collection<URI> existing = taxa.isEmpty() ? List.of() : sparql.getExistingUris(TaxonModel.class, taxa, true);
        for (GeneticResourceModel model : models) {
            if (model.getTaxon() != null) {
                URI taxon = model.getTaxon().getUri();
                if (!SPARQLDeserializers.containsURI(existing, taxon)) {
                    errors.addError(model, "No taxon found with this URI: " + taxon);
                }
            }
        }
    }

    /**
     * Sources, variety, accession and parents must be stored genetic resources, or resources of the same batch.
     */
    private void checkLinkedResourcesExist(List<GeneticResourceModel> models,
            MultipleErrorObjectList<MultipleCreateUpdateErrorObject, GeneticResourceModel> errors) throws Exception {
        Set<URI> inBatch = models.stream()
                .map(SPARQLResourceModel::getUri)
                .filter(Objects::nonNull)
                .map(SPARQLDeserializers::formatURI)
                .collect(Collectors.toSet());
        Set<URI> cited = new HashSet<>();
        for (GeneticResourceModel model : models) {
            linkedUris(model).forEach(uri -> {
                if (uri != null && URIDeserializer.validateURI(uri.toString())) {
                    cited.add(uri);
                }
            });
        }
        Collection<URI> existing = getExistingUris(new ArrayList<>(cited));

        for (GeneticResourceModel model : models) {
            for (URI uri : linkedUris(model).toList()) {
                if (uri == null || !URIDeserializer.validateURI(uri.toString())) {
                    errors.addError(model, "Invalid linked genetic resource URI: " + uri);
                } else if (!SPARQLDeserializers.containsURI(existing, uri) && !inBatch.contains(SPARQLDeserializers.formatURI(uri))) {
                    errors.addError(model, "No genetic resource found with this URI: " + uri);
                }
            }
        }
    }

    /**
     * Describes the batch in RDF and runs the SHACL rules.
     */
    private void checkBiologicalRules(List<GeneticResourceModel> models,
            MultipleErrorObjectList<MultipleCreateUpdateErrorObject, GeneticResourceModel> errors) throws Exception {
        Map<Resource, GeneticResourceModel> byNode = new HashMap<>();
        Model data = new LinkedHashModel();
        for (int i = 0; i < models.size(); i++) {
            GeneticResourceModel model = models.get(i);
            IRI node = model.getUri() == null
                    ? VF.createIRI(TEMPORARY_IRI_PREFIX + i)
                    : iri(model.getUri());
            byNode.put(node, model);
            describe(data, node, model);
        }

        Map<Resource, List<String>> violations = new GeneticResourceShaclValidator(sparql, currentUser.getLanguage()).validate(data);
        violations.forEach((node, messages) -> {
            GeneticResourceModel model = byNode.get(node);
            if (model != null) {
                messages.forEach(message -> errors.addError(model, message));
            }
        });
    }

    /**
     * What the SHACL rules read: type, name, taxon, NCBI assembly accession and the links to other resources.
     */
    static void describe(Model data, IRI node, GeneticResourceModel model) {
        data.add(node, RDF.TYPE, iri(model.getType()));
        if (model.getName() != null && !model.getName().isBlank()) {
            data.add(node, RDFS.LABEL, VF.createLiteral(model.getName()));
        }
        if (model.getTaxon() != null) {
            data.add(node, iri(Oeso.hasTaxon.getURI()), iri(model.getTaxon().getUri()));
        }
        if (model.getNcbiAssemblyId() != null) {
            data.add(node, iri(Oeso.hasNCBIRefSeqAssemblyID.getURI()), VF.createLiteral(model.getNcbiAssemblyId()));
        }
        addLinks(data, node, Oeso.fromGeneticResource.getURI(), model.getSources());
        addLinks(data, node, Oeso.fromVariety.getURI(), single(model.getVariety()));
        addLinks(data, node, Oeso.fromAccession.getURI(), single(model.getAccession()));
        addLinks(data, node, Oeso.hasParentGeneticResource.getURI(), model.getParents());
        addLinks(data, node, Oeso.hasParentGermplasmM.getURI(), model.getParentsM());
        addLinks(data, node, Oeso.hasParentGermplasmF.getURI(), model.getParentsF());
    }

   

    private static void throwIfErrors(MultipleErrorObjectList<MultipleCreateUpdateErrorObject, GeneticResourceModel> errors,
                                      String action) throws MultipleErrorListException {
        if (errors.hasErrors()) {
            throw new MultipleErrorListException("getting errors while " + action + " genetic resource", errors);
        }
    }

    private static Stream<URI> linkedUris(GeneticResourceModel model) {
        return Stream.of(model.getSources(), single(model.getVariety()), single(model.getAccession()),
                        model.getParents(), model.getParentsM(), model.getParentsF())
                .filter(Objects::nonNull)
                .flatMap(List::stream)
                .filter(Objects::nonNull)
                .map(SPARQLResourceModel::getUri);
    }

    private static List<GeneticResourceModel> single(GeneticResourceModel model) {
        return model == null ? null : List.of(model);
    }

    private static void addLinks(Model data, IRI node, String property, List<GeneticResourceModel> targets) {
        if (targets == null) {
            return;
        }
        for (GeneticResourceModel target : targets) {
            if (target != null && target.getUri() != null) {
                data.add(node, iri(property), iri(target.getUri()));
            }
        }
    }

    private static IRI iri(URI uri) {
        return iri(uri.toString());
    }

    private static IRI iri(String uri) {
        return VF.createIRI(SPARQLDeserializers.getExpandedURI(uri));
    }
}
