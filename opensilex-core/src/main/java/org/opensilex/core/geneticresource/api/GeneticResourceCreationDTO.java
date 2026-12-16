//******************************************************************************
//                          GeneticResourceCreationDTO.java
// OpenSILEX - Licence AGPL V3.0 - https://www.gnu.org/licenses/agpl-3.0.en.html
// Copyright © INRAE 2026.
//******************************************************************************
package org.opensilex.core.geneticresource.api;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonPropertyOrder;
import io.swagger.annotations.ApiModel;
import io.swagger.annotations.ApiModelProperty;
import org.opensilex.core.geneticresource.dal.GeneticResourceMetadataModel;
import org.opensilex.core.geneticresource.dal.GeneticResourceModel;
import org.opensilex.core.ontology.api.RDFObjectRelationDTO;
import org.opensilex.core.taxon.dal.TaxonModel;
import org.opensilex.security.group.dal.GroupModel;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * @author efernandez
 * A genetic resource to create (or to update, see {@link GeneticResourceUpdateDTO}).
 * <p>
 * The checks (mandatory name and taxon, URI formats, biological rules) are made by the business layer, so that an
 * import returns every error of every line at once.
 */
@ApiModel
@JsonPropertyOrder({"uri", "rdf_type", "name", "synonyms", "code", "taxon", "sources", "variety", "accession",
        "parents", "parents_m", "parents_f", "institute", "production_year", "description", "website", "ncbi_assembly_id",
        "relations", "metadata", "is_public", "groups"})
public class GeneticResourceCreationDTO {

    @JsonProperty("uri")
    @ApiModelProperty(value = "URI, generated when empty", example = "http://opensilex.test/id/germplasm/strain.k-12")
    protected String uri;

    @JsonProperty("rdf_type")
    @ApiModelProperty(value = "Type: GeneticResource or one of its sub-classes", example = "http://www.opensilex.org/vocabulary/oeso#Strain",
            required = true)
    protected URI rdfType;

    @ApiModelProperty(value = "Name", example = "K-12", required = true)
    protected String name;

    @ApiModelProperty(value = "Other names")
    protected List<String> synonyms;

    @ApiModelProperty(value = "Code (accession number, variety code...)", example = "K12")
    protected String code;

    @ApiModelProperty(value = "Taxon URI (a species, or a genus when the type allows it)", required = true,
            example = "http://opensilex.test/id/taxon/species/escherichia_coli")
    protected URI taxon;

    @ApiModelProperty(value = "Genetic resources it derives from (fromGeneticResource)")
    protected List<URI> sources;

    @ApiModelProperty(value = "Variety it derives from (accession, plant material lot)")
    protected URI variety;

    @ApiModelProperty(value = "Accession it derives from (plant material lot)")
    protected URI accession;

    @ApiModelProperty(value = "Parents")
    protected List<URI> parents;

    @JsonProperty("parents_m")
    @ApiModelProperty(value = "Male parents")
    protected List<URI> parentsM;

    @JsonProperty("parents_f")
    @ApiModelProperty(value = "Female parents")
    protected List<URI> parentsF;

    @ApiModelProperty(value = "Institute", example = "INRAE")
    protected String institute;

    @JsonProperty("production_year")
    @ApiModelProperty(value = "Production year", example = "2020")
    protected Integer productionYear;

    @ApiModelProperty(value = "Description")
    protected String description;

    @ApiModelProperty(value = "Website")
    protected URI website;

    @JsonProperty("ncbi_assembly_id")
    @ApiModelProperty(value = "NCBI assembly accession of a genome assembly", example = "GCF_000005845.2")
    protected String ncbiAssemblyId;

    @ApiModelProperty(value = "Extra properties declared on the type by an ontology extension (property URI and value). "
            + "A property that has its own field (taxon, sources, parents...) is refused here.")
    protected List<RDFObjectRelationDTO> relations;

    @ApiModelProperty(value = "Attributes (key: value)")
    protected Map<String, String> metadata;

    @JsonProperty("is_public")
    @ApiModelProperty(value = "Visible by every user", example = "true")
    protected Boolean isPublic = true;

    @ApiModelProperty(value = "Groups that can see it when it is not public")
    protected List<URI> groups = new ArrayList<>();

    /**
     * @throws URISyntaxException if the URI of the resource cannot be parsed
     */
    public GeneticResourceModel newModel() throws URISyntaxException {
        GeneticResourceModel model = new GeneticResourceModel();
        if (uri != null && !uri.isBlank()) {
            model.setUri(new URI(uri));
        }
        model.setType(rdfType);
        if (name != null) {
            model.setName(name);
        }
        model.setSynonyms(synonyms == null ? null : new ArrayList<>(synonyms));
        model.setCode(code);
        if (taxon != null) {
            model.setTaxon(new TaxonModel(taxon));
        }
        model.setSources(references(sources));
        model.setVariety(reference(variety));
        model.setAccession(reference(accession));
        model.setParents(references(parents));
        model.setParentsM(references(parentsM));
        model.setParentsF(references(parentsF));
        model.setInstitute(institute);
        model.setProductionYear(productionYear);
        model.setComment(description);
        model.setWebsite(website);
        model.setNcbiAssemblyId(ncbiAssemblyId);
        if (metadata != null) {
            model.setMetadata(new GeneticResourceMetadataModel(metadata));
        }
        model.setIsPublic(isPublic == null || isPublic);
        List<GroupModel> groupModels = new ArrayList<>();
        if (groups != null) {
            for (URI group : groups) {
                GroupModel groupModel = new GroupModel();
                groupModel.setUri(group);
                groupModels.add(groupModel);
            }
        }
        model.setGroups(groupModels);
        return model;
    }

    private static GeneticResourceModel reference(URI uri) {
        if (uri == null) {
            return null;
        }
        GeneticResourceModel model = new GeneticResourceModel();
        model.setUri(uri);
        return model;
    }

    private static List<GeneticResourceModel> references(List<URI> uris) {
        return uris == null ? null : uris.stream().map(GeneticResourceCreationDTO::reference).toList();
    }

    public String getUri() {
        return uri;
    }

    public void setUri(String uri) {
        this.uri = uri;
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

    public List<String> getSynonyms() {
        return synonyms;
    }

    public void setSynonyms(List<String> synonyms) {
        this.synonyms = synonyms;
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

    public List<URI> getSources() {
        return sources;
    }

    public void setSources(List<URI> sources) {
        this.sources = sources;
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

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public URI getWebsite() {
        return website;
    }

    public void setWebsite(URI website) {
        this.website = website;
    }

    public String getNcbiAssemblyId() {
        return ncbiAssemblyId;
    }

    public void setNcbiAssemblyId(String ncbiAssemblyId) {
        this.ncbiAssemblyId = ncbiAssemblyId;
    }

    public List<RDFObjectRelationDTO> getRelations() {
        return relations;
    }

    public void setRelations(List<RDFObjectRelationDTO> relations) {
        this.relations = relations;
    }

    public Map<String, String> getMetadata() {
        return metadata;
    }

    public void setMetadata(Map<String, String> metadata) {
        this.metadata = metadata;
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
