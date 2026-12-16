//******************************************************************************
//                          GeneticResourceExportDTO.java
// OpenSILEX - Licence AGPL V3.0 - https://www.gnu.org/licenses/agpl-3.0.en.html
// Copyright © INRAE 2026.
//******************************************************************************
package org.opensilex.core.geneticresource.api;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.annotations.ApiModel;
import io.swagger.annotations.ApiModelProperty;
import org.opensilex.core.geneticresource.dal.GeneticResourceSearchFilter;
import org.opensilex.utils.OrderBy;

import java.net.URI;
import java.util.List;

/**
 * @author efernandez
 * Which genetic resources to export: the search criteria, or a list of URIs. Everything matching is exported 
 */
@ApiModel
public class GeneticResourceExportDTO {

    @ApiModelProperty(value = "URIs to export")
    private List<URI> uris;

    @JsonProperty("rdf_type")
    @ApiModelProperty(value = "Type, sub-types included")
    private URI rdfType;

    @ApiModelProperty(value = "Regex on the name and synonyms")
    private String name;

    @ApiModelProperty(value = "Regex on the code")
    private String code;

    private URI taxon;

    private URI kingdom;

    private URI variety;

    private URI accession;

    @ApiModelProperty(value = "Resources derived from this one")
    private URI source;

    private String institute;

    @JsonProperty("production_year")
    private Integer productionYear;

    private URI experiment;

    private URI group;

    private List<URI> parents;

    @JsonProperty("parents_m")
    private List<URI> parentsM;

    @JsonProperty("parents_f")
    private List<URI> parentsF;

    @ApiModelProperty(value = "Attributes", example = "{\"origin\": \"lab\"}")
    private String metadata;

    @JsonProperty("is_public")
    private Boolean isPublic;

    @JsonProperty("order_by")
    private List<OrderBy> orderBy;

    public GeneticResourceSearchFilter toFilter() {
        GeneticResourceSearchFilter filter = new GeneticResourceSearchFilter()
                .setUris(uris)
                .setType(rdfType)
                .setName(name)
                .setCode(code)
                .setTaxon(taxon)
                .setKingdom(kingdom)
                .setVariety(variety)
                .setAccession(accession)
                .setSource(source)
                .setInstitute(institute)
                .setProductionYear(productionYear)
                .setExperiment(experiment)
                .setGroup(group)
                .setParents(parents)
                .setParentsM(parentsM)
                .setParentsF(parentsF)
                .setMetadata(metadata)
                .setIsPublic(isPublic);
        filter.setOrderByList(orderBy);
        filter.setPageSize(0);
        return filter;
    }

    public List<URI> getUris() {
        return uris;
    }

    public void setUris(List<URI> uris) {
        this.uris = uris;
    }

    public URI getRdfType() {
        return rdfType;
    }

    public void setRdfType(URI rdfType) {
        this.rdfType = rdfType;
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

    public URI getKingdom() {
        return kingdom;
    }

    public void setKingdom(URI kingdom) {
        this.kingdom = kingdom;
    }

    public URI getVariety() {
        return variety;
    }

    public void setVariety(URI variety) {
        this.variety = variety;
    }

    public URI getAccession() {
        return accession;
    }

    public void setAccession(URI accession) {
        this.accession = accession;
    }

    public URI getSource() {
        return source;
    }

    public void setSource(URI source) {
        this.source = source;
    }

    public String getInstitute() {
        return institute;
    }

    public void setInstitute(String institute) {
        this.institute = institute;
    }

    public Integer getProductionYear() {
        return productionYear;
    }

    public void setProductionYear(Integer productionYear) {
        this.productionYear = productionYear;
    }

    public URI getExperiment() {
        return experiment;
    }

    public void setExperiment(URI experiment) {
        this.experiment = experiment;
    }

    public URI getGroup() {
        return group;
    }

    public void setGroup(URI group) {
        this.group = group;
    }

    public List<URI> getParents() {
        return parents;
    }

    public void setParents(List<URI> parents) {
        this.parents = parents;
    }

    public List<URI> getParentsM() {
        return parentsM;
    }

    public void setParentsM(List<URI> parentsM) {
        this.parentsM = parentsM;
    }

    public List<URI> getParentsF() {
        return parentsF;
    }

    public void setParentsF(List<URI> parentsF) {
        this.parentsF = parentsF;
    }

    public String getMetadata() {
        return metadata;
    }

    public void setMetadata(String metadata) {
        this.metadata = metadata;
    }

    public Boolean getIsPublic() {
        return isPublic;
    }

    public void setIsPublic(Boolean isPublic) {
        this.isPublic = isPublic;
    }

    public List<OrderBy> getOrderBy() {
        return orderBy;
    }

    public void setOrderBy(List<OrderBy> orderBy) {
        this.orderBy = orderBy;
    }
}
