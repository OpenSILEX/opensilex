//******************************************************************************
//                          GeneticResourceDAO.java
// OpenSILEX - Licence AGPL V3.0 - https://www.gnu.org/licenses/agpl-3.0.en.html
// Copyright © INRAE 2026.
//******************************************************************************
package org.opensilex.core.geneticresource.dal;

import com.mongodb.client.ClientSession;
import com.mongodb.client.model.IndexOptions;
import com.mongodb.client.model.Indexes;
import org.apache.commons.collections4.CollectionUtils;
import org.apache.commons.collections4.MapUtils;
import org.apache.commons.collections4.SetUtils;
import org.bson.Document;
import org.opensilex.core.germplasm.dal.GermplasmDAO;
import org.opensilex.nosql.distributed.SparqlMongoTransaction;
import org.opensilex.nosql.exceptions.NoSQLInvalidURIException;
import org.opensilex.nosql.mongodb.MongoModel;
import org.opensilex.nosql.mongodb.metadata.MetaDataModel;
import org.opensilex.nosql.mongodb.metadata.MetadataSearchFilter;
import org.opensilex.nosql.mongodb.service.v2.MongoDBServiceV2;
import org.opensilex.security.account.dal.AccountModel;
import org.opensilex.security.group.dal.GroupModel;
import org.opensilex.sparql.deserializer.SPARQLDeserializers;
import org.opensilex.sparql.exceptions.SPARQLException;
import org.opensilex.sparql.model.SPARQLResourceModel;
import org.opensilex.sparql.service.SPARQLService;
import org.opensilex.utils.ListWithPagination;

import java.net.URI;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Data access of the genetic resources: RDF (triplestore) for the resource, MongoDB for its free attributes.
 * Both are written in one transaction.
 */
public class GeneticResourceDAO {

    /** Same collection as the germplasm attributes: the two services share the attributes. */
    public static final String ATTRIBUTES_COLLECTION_NAME = GermplasmDAO.ATTRIBUTES_COLLECTION_NAME;

    private final SPARQLService sparql;
    private final MongoDBServiceV2 nosql;
    private final GeneticResourceSparqlDAO sparqlDAO;
    private final GeneticResourceMetadataDAO metadataDAO;

    public GeneticResourceDAO(SPARQLService sparql, MongoDBServiceV2 nosql) {
        this.sparql = sparql;
        this.nosql = nosql;
        this.sparqlDAO = new GeneticResourceSparqlDAO(sparql);
        this.metadataDAO = new GeneticResourceMetadataDAO(nosql, ATTRIBUTES_COLLECTION_NAME);
        nosql.getDatabase().getCollection(ATTRIBUTES_COLLECTION_NAME, MetaDataModel.class)
                .createIndex(Indexes.ascending(MongoModel.URI_FIELD), new IndexOptions().unique(true));
    }


    public GeneticResourceModel create(GeneticResourceModel model) throws Exception {
        new SparqlMongoTransaction(sparql, nosql).execute(session -> {
            sparqlDAO.create(model);
            createMetadata(session, model);
            return null;
        });
        return model;
    }

    /**
     * Creates many resources at once. WARNING: the caller must check before that their URIs are not used.
     * <p>
     * A resource may cite another one of the list (an accession and its variety): the ORM refuses a link to a resource
     * not yet stored, so the list is written in rounds, the cited resources first, in one transaction.
     */
    public List<GeneticResourceModel> createListWithoutUriExistsCheck(List<GeneticResourceModel> models) throws Exception {
        new SparqlMongoTransaction(sparql, nosql).execute(session -> {
            for (List<GeneticResourceModel> round : roundsByDependencies(models)) {
                sparql.create(sparql.getDefaultGraph(GeneticResourceModel.class), round, SPARQLService.DEFAULT_MAX_INSTANCE_PER_QUERY, false, true);
            }
            for (GeneticResourceModel model : models) {
                createMetadata(session, model);
            }
            return null;
        });
        return models;
    }

    /**
     * Splits the list in rounds: a resource comes after the resources of the list it cites.
     * A cycle (refused before by the business checks) ends in a last round, which the ORM rejects.
     */
    static List<List<GeneticResourceModel>> roundsByDependencies(List<GeneticResourceModel> models) {
        Set<URI> pending = models.stream()
                .map(SPARQLResourceModel::getUri)
                .filter(Objects::nonNull)
                .map(SPARQLDeserializers::formatURI)
                .collect(Collectors.toCollection(HashSet::new));
        List<GeneticResourceModel> remaining = new ArrayList<>(models);
        List<List<GeneticResourceModel>> rounds = new ArrayList<>();
        while (!remaining.isEmpty()) {
            List<GeneticResourceModel> round = remaining.stream()
                    .filter(model -> linkedUris(model).noneMatch(pending::contains))
                    .toList();
            if (round.isEmpty()) {
                round = remaining;
            }
            rounds.add(round);
            remaining.removeAll(round);
            round.stream().map(SPARQLResourceModel::getUri).filter(Objects::nonNull)
                    .map(SPARQLDeserializers::formatURI).forEach(pending::remove);
        }
        return rounds;
    }

    private static Stream<URI> linkedUris(GeneticResourceModel model) {
        return Stream.of(model.getSources(), model.getParents(), model.getParentsM(), model.getParentsF(),
                        model.getVariety() == null ? null : List.of(model.getVariety()),
                        model.getAccession() == null ? null : List.of(model.getAccession()))
                .filter(Objects::nonNull)
                .flatMap(List::stream)
                .filter(link -> link != null && link.getUri() != null)
                .map(link -> SPARQLDeserializers.formatURI(link.getUri()));
    }

    public GeneticResourceModel update(GeneticResourceModel model, AccountModel user) throws Exception {
        new SparqlMongoTransaction(sparql, nosql).execute(session -> {
            sparqlDAO.update(model, user);
            upsertMetadata(session, model);
            return null;
        });
        return model;
    }

    /**
     * Updates many resources at once, without access check (the caller checks it).
     */
    public List<GeneticResourceModel> updateList(List<GeneticResourceModel> models) throws Exception {
        new SparqlMongoTransaction(sparql, nosql).execute(session -> {
            sparql.update(models, null);
            for (GeneticResourceModel model : models) {
                upsertMetadata(session, model);
            }
            return null;
        });
        return models;
    }

    public void delete(URI uri, AccountModel user) throws Exception {
        new SparqlMongoTransaction(sparql, nosql).execute(session -> {
            if (metadataDAO.exists(uri)) {
                metadataDAO.delete(session, uri);
            }
            sparqlDAO.delete(uri, user);
            return null;
        });
    }


    /**
     * @param withNested 
     */
    public GeneticResourceModel get(URI uri, AccountModel user, boolean withNested) throws Exception {
        GeneticResourceModel resource = sparqlDAO.get(uri, user, withNested);
        if (resource != null) {
            resource.setMetadata(getStoredMetadata(resource.getUri()));
        }
        return resource;
    }

    /**
     * @param fetchMetadata      
     * @param fetchNestedObjects
     */
    public ListWithPagination<GeneticResourceModel> search(GeneticResourceSearchFilter filter,
                                                           boolean fetchMetadata,
                                                           boolean fetchNestedObjects) throws Exception {
        // the attribute filter gives a list of URIs, intersected with the given URIs
        Set<URI> uris = new HashSet<>();
        if (filter.getMetadata() != null) {
            MetadataSearchFilter metadataFilter = new MetadataSearchFilter();
            metadataFilter.setAttributes(Document.parse(filter.getMetadata()));
            uris.addAll(metadataDAO.distinctUris(metadataFilter));
            if (uris.isEmpty()) {
                return new ListWithPagination<>(Collections.emptyList());
            }
            if (CollectionUtils.isNotEmpty(filter.getUris())) {
                uris.retainAll(filter.getUris());
                if (uris.isEmpty()) {
                    return new ListWithPagination<>(Collections.emptyList());
                }
            }
            filter.setUris(new ArrayList<>(uris));
        }

        ListWithPagination<GeneticResourceModel> models = sparqlDAO.search(filter, fetchNestedObjects);
        if (fetchMetadata) {
            metadataDAO.getMetaDataAssociatedTo(models.getList(), GeneticResourceModel::setMetadata);
        }
        return models;
    }

    public int countInGroup(URI group, String lang) throws Exception {
        return sparqlDAO.countInGroup(group, lang);
    }

    public boolean isGeneticResourceType(URI rdfType) throws SPARQLException {
        return sparqlDAO.isGeneticResourceType(rdfType);
    }

    /**
     * @return the taxon of each resource that has one, by formatted URI
     */
    public Map<URI, URI> getTaxa(Collection<URI> resources) throws SPARQLException {
        return sparqlDAO.getTaxa(resources);
    }

    public boolean isLinkedToSth(URI uri) throws SPARQLException {
        return sparqlDAO.isLinkedToSth(uri);
    }

    /**
     * @return the existing genetic resources among the given URIs
     */
    public Collection<URI> checkExistence(List<URI> uris) throws Exception {
        return sparql.getExistingUris(GeneticResourceModel.class, uris, true);
    }

    /**
     * @return the given URIs the user cannot see.
     * URIs that do not exist are not in the result.
     */
    public Set<URI> getUnauthorizedResources(Collection<URI> uris, AccountModel account) throws Exception {
        Collection<URI> existing = checkExistence(new ArrayList<>(uris));
        if (CollectionUtils.isEmpty(existing) || account.isAdmin()) {
            return Set.of();
        }
        GeneticResourceSearchFilter allowedFilter = new GeneticResourceSearchFilter()
                .setUris(new ArrayList<>(existing))
                .setUser(account);
        allowedFilter.setPageSize(0);
        Set<URI> allowed = search(allowedFilter, false, false).getList().stream()
                .map(SPARQLResourceModel::getUri)
                .map(SPARQLDeserializers::formatURI)
                .collect(Collectors.toUnmodifiableSet());
        Set<URI> existingFormatted = existing.stream().map(SPARQLDeserializers::formatURI).collect(Collectors.toSet());
        return SetUtils.difference(existingFormatted, allowed);
    }

    public Set<String> getDistinctAttributes(AccountModel user, List<GroupModel> userGroups) {
        return metadataDAO.getDistinctKeys(user, userGroups);
    }

    public Set<String> getDistinctAttributeValues(String attribute, String attributeValue, int page, int pageSize) {
        return metadataDAO.getDistinctValues(attribute, attributeValue, page, pageSize);
    }


    private void createMetadata(ClientSession session, GeneticResourceModel model) throws Exception {
        if (model.getMetadata() != null && MapUtils.isNotEmpty(model.getMetadata().getAttributes())) {
            copyVisibility(model.getMetadata(), model);
            metadataDAO.create(session, model.getMetadata());
        }
    }

    /**
     * Writes the attributes given with the resource, or deletes the stored ones if none is given.
     */
    private void upsertMetadata(ClientSession session, GeneticResourceModel model) throws Exception {
        GeneticResourceMetadataModel metadata = model.getMetadata();
        if (metadata != null && MapUtils.isNotEmpty(metadata.getAttributes())) {
            // the publisher is not in the update request: read it from the stored resource
            copyVisibility(metadata, sparql.getByURI(GeneticResourceModel.class, model.getUri(), null));
            metadataDAO.upsert(session, metadata);
        } else if (getStoredMetadata(model.getUri()) != null) {
            metadataDAO.delete(session, model.getUri());
        }
    }

    /**
     * Copies URI, publisher and visibility of the resource into its attributes, to filter the attribute keys by user.
     */
    private static void copyVisibility(GeneticResourceMetadataModel metadata, GeneticResourceModel resource) {
        if (resource == null) {
            return;
        }
        metadata.setUri(resource.getUri());
        metadata.setPublisher(resource.getPublisher());
        metadata.setIsPublic(resource.getIsPublic());
        if (CollectionUtils.isNotEmpty(resource.getGroups())) {
            metadata.setGroups(resource.getGroups().stream().map(SPARQLResourceModel::getUri).toList());
        }
    }

    private GeneticResourceMetadataModel getStoredMetadata(URI uri) {
        try {
            return metadataDAO.get(uri);
        } catch (NoSQLInvalidURIException e) {
            return null;
        }
    }
}
