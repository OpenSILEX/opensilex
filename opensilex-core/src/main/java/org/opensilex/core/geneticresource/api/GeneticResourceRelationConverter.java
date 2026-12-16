//******************************************************************************
//                          GeneticResourceRelationConverter.java
// OpenSILEX - Licence AGPL V3.0 - https://www.gnu.org/licenses/agpl-3.0.en.html
// Copyright © INRAE 2026.
//******************************************************************************
package org.opensilex.core.geneticresource.api;

import org.apache.commons.collections4.CollectionUtils;
import org.opensilex.core.geneticresource.dal.GeneticResourceModel;
import org.opensilex.core.ontology.Oeso;
import org.opensilex.core.ontology.api.RDFObjectDTO;
import org.opensilex.core.ontology.api.RDFObjectRelationDTO;
import org.opensilex.server.exceptions.InvalidValueException;
import org.opensilex.sparql.deserializer.SPARQLDeserializers;
import org.opensilex.sparql.ontology.dal.ClassModel;
import org.opensilex.sparql.ontology.dal.OntologyDAO;
import org.opensilex.sparql.service.SPARQLService;

import java.net.URI;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * @author efernandez
 * Adds the extra properties of a genetic resource ({@code relations}): the properties an ontology extension declares
 * on a type, with an OWL restriction (as for the germplasm service).
 * <p>
 * A property that has its own field (taxon, sources, parents, code...) is refused here: it must be sent in its field,
 * so that the business rules check it.
 */
final class GeneticResourceRelationConverter {

    private final SPARQLService sparql;
    private final OntologyDAO ontologyDAO;
    private final String lang;
    private final Set<String> fieldProperties;
    /** By type; null when the type is unknown (reported by the business checks). */
    private final Map<URI, ClassModel> classModels = new HashMap<>();

    GeneticResourceRelationConverter(SPARQLService sparql, String lang) throws Exception {
        this.sparql = sparql;
        this.ontologyDAO = new OntologyDAO(sparql);
        this.lang = lang;
        this.fieldProperties = sparql.getForClass(GeneticResourceModel.class).getClassAnalyzer().getManagedPropertiesUris().stream()
                .map(SPARQLDeserializers::getExpandedURI)
                .collect(Collectors.toSet());
    }

    /**
     * Validates the relations against the type of the model, then adds the valid ones to it.
     *
     * @return the error messages; empty if every relation is valid
     */
    List<String> addRelations(GeneticResourceModel model, List<RDFObjectRelationDTO> relations) throws Exception {
        List<String> errors = new ArrayList<>();
        if (CollectionUtils.isEmpty(relations) || model.getType() == null) {
            // an unknown or missing type is reported by the business checks
            return errors;
        }
        ClassModel classModel = classModel(model.getType());
        if (classModel == null) {
            return errors;
        }
        URI graph = sparql.getDefaultGraphURI(GeneticResourceModel.class);
        for (RDFObjectRelationDTO relation : relations) {
            if (relation.getProperty() == null) {
                errors.add("A relation has no property");
            } else if (fieldProperties.contains(SPARQLDeserializers.getExpandedURI(relation.getProperty()))) {
                errors.add("Property " + relation.getProperty() + " has its own field: send it in this field, not in relations");
            } else {
                try {
                    RDFObjectDTO.validatePropertiesAndAddToObject(graph, classModel, model, List.of(relation), ontologyDAO);
                } catch (InvalidValueException e) {
                    errors.add(e.getErrorMessage());
                }
            }
        }
        return errors;
    }

    private ClassModel classModel(URI type) {
        if (!classModels.containsKey(type)) {
            ClassModel classModel;
            try {
                classModel = ontologyDAO.getClassModel(type, URI.create(Oeso.GeneticResource.getURI()), lang);
            } catch (Exception e) {
                classModel = null;
            }
            classModels.put(type, classModel);
        }
        return classModels.get(type);
    }
}
