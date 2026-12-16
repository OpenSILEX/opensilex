//******************************************************************************
//                          GeneticResourceGetListDTO.java
// OpenSILEX - Licence AGPL V3.0 - https://www.gnu.org/licenses/agpl-3.0.en.html
// Copyright © INRAE 2026.
//******************************************************************************
package org.opensilex.core.geneticresource.api;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonPropertyOrder;
import io.swagger.annotations.ApiModel;
import org.opensilex.core.geneticresource.dal.GeneticResourceModel;
import org.opensilex.sparql.model.SPARQLResourceModel;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;

/**
 * @author efernandez
 * A genetic resource in a list (search result, parent): the main fields only.
 */
@ApiModel
@JsonPropertyOrder({"uri", "rdf_type", "rdf_type_name", "name", "code", "taxon", "taxon_name", "is_public", "groups"})
public class GeneticResourceGetListDTO {

    protected URI uri;

    @JsonProperty("rdf_type")
    protected URI rdfType;

    @JsonProperty("rdf_type_name")
    protected String rdfTypeName;

    protected String name;

    protected String code;

    protected URI taxon;

    @JsonProperty("taxon_name")
    protected String taxonName;

    @JsonProperty("is_public")
    protected Boolean isPublic;

    protected List<URI> groups = new ArrayList<>();

    public static GeneticResourceGetListDTO fromModel(GeneticResourceModel model) {
        GeneticResourceGetListDTO dto = new GeneticResourceGetListDTO();
        dto.fill(model);
        return dto;
    }

    protected void fill(GeneticResourceModel model) {
        uri = model.getUri();
        rdfType = model.getType();
        if (model.getTypeLabel() != null) {
            rdfTypeName = model.getTypeLabel().getDefaultValue();
        }
        name = model.getName();
        code = model.getCode();
        if (model.getTaxon() != null) {
            taxon = model.getTaxon().getUri();
            taxonName = model.getTaxon().getName();
        }
        isPublic = model.getIsPublic() == null || model.getIsPublic();
        groups = SPARQLResourceModel.getUriList(model.getGroups());
    }

    public URI getUri() {
        return uri;
    }

    public void setUri(URI uri) {
        this.uri = uri;
    }

    public URI getRdfType() {
        return rdfType;
    }

    public void setRdfType(URI rdfType) {
        this.rdfType = rdfType;
    }

    public String getRdfTypeName() {
        return rdfTypeName;
    }

    public void setRdfTypeName(String rdfTypeName) {
        this.rdfTypeName = rdfTypeName;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getCode() {
        return code;
    }

    public void setCode(String code) {
        this.code = code;
    }

    public URI getTaxon() {
        return taxon;
    }

    public void setTaxon(URI taxon) {
        this.taxon = taxon;
    }

    public String getTaxonName() {
        return taxonName;
    }

    public void setTaxonName(String taxonName) {
        this.taxonName = taxonName;
    }

    public Boolean getIsPublic() {
        return isPublic;
    }

    public void setIsPublic(Boolean isPublic) {
        this.isPublic = isPublic;
    }

    public List<URI> getGroups() {
        return groups;
    }

    public void setGroups(List<URI> groups) {
        this.groups = groups;
    }
}
