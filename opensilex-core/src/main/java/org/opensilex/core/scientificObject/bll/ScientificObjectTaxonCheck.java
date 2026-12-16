//******************************************************************************
//                          ScientificObjectTaxonCheck.java
// OpenSILEX - Licence AGPL V3.0 - https://www.gnu.org/licenses/agpl-3.0.en.html
// Copyright © INRAE 2026.
//******************************************************************************
package org.opensilex.core.scientificObject.bll;

import org.opensilex.core.geneticresource.dal.GeneticResourceDAO;
import org.opensilex.core.ontology.Oeso;
import org.opensilex.core.scientificObject.dal.ScientificObjectModel;
import org.opensilex.sparql.deserializer.SPARQLDeserializers;
import org.opensilex.sparql.model.SPARQLModelRelation;

import java.net.URI;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * A scientific object may give its taxon (hasTaxon) and its genetic resources (hasGeneticResource): when it gives both,
 * each genetic resource must have this taxon. A genetic resource without taxon (data not yet migrated) is not checked.
 */
public class ScientificObjectTaxonCheck {

    public static final String MESSAGE =
            "The taxon of the scientific object (%s) is not the taxon of its genetic resource %s (%s)";

    private final GeneticResourceDAO geneticResourceDAO;

    public ScientificObjectTaxonCheck(GeneticResourceDAO geneticResourceDAO) {
        this.geneticResourceDAO = geneticResourceDAO;
    }

    /**
     * @param objects scientific objects with their relations
     * @return the error message of each incoherent object (one query for all the objects)
     */
    public Map<ScientificObjectModel, String> check(List<ScientificObjectModel> objects) throws Exception {
        Map<ScientificObjectModel, String> errors = new IdentityHashMap<>();
        Set<URI> resources = new HashSet<>();
        for (ScientificObjectModel object : objects) {
            if (taxonOf(object) != null) {
                object.getRelations(Oeso.hasGeneticResource).forEach(relation -> resources.add(uri(relation)));
            }
        }
        if (resources.isEmpty()) {
            return errors;
        }

        Map<URI, URI> taxa = geneticResourceDAO.getTaxa(resources);
        for (ScientificObjectModel object : objects) {
            URI taxon = taxonOf(object);
            if (taxon == null) {
                continue;
            }
            object.getRelations(Oeso.hasGeneticResource)
                    .map(ScientificObjectTaxonCheck::uri)
                    .filter(resource -> taxa.containsKey(resource)
                            && !SPARQLDeserializers.compareURIs(taxa.get(resource), taxon))
                    .findFirst()
                    .ifPresent(resource -> errors.put(object,
                            String.format(MESSAGE, taxon, resource, taxa.get(resource))));
        }
        return errors;
    }

    /**
     * @return the taxon given on the object, or null
     */
    private static URI taxonOf(ScientificObjectModel object) {
        if (object.getRelations() == null) {
            return null;
        }
        return object.getRelations(Oeso.hasTaxon).findFirst().map(ScientificObjectTaxonCheck::uri).orElse(null);
    }

    private static URI uri(SPARQLModelRelation relation) {
        return SPARQLDeserializers.formatURI(URI.create(relation.getValue()));
    }
}
