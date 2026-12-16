//******************************************************************************
//                          GeneticResourceGetDTO.java
// OpenSILEX - Licence AGPL V3.0 - https://www.gnu.org/licenses/agpl-3.0.en.html
// Copyright © INRAE 2026.
//******************************************************************************
package org.opensilex.core.geneticresource.api;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonPropertyOrder;
import io.swagger.annotations.ApiModel;
import org.opensilex.core.geneticresource.dal.GeneticResourceModel;
import org.opensilex.core.ontology.api.RDFObjectRelationDTO;
import org.opensilex.security.user.api.UserGetDTO;
import org.opensilex.sparql.model.SPARQLResourceModel;

import java.net.URI;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

/**
 * @author efernandez
 * A genetic resource with every field.
 */
@ApiModel
@JsonPropertyOrder({"uri", "publisher", "publication_date", "last_updated_date", "rdf_type", "rdf_type_name", "name",
        "synonyms", "code", "taxon", "taxon_name", "sources", "variety", "accession", "parents", "parents_m", "parents_f",
        "institute", "production_year", "description", "website", "ncbi_assembly_id", "is_public", "groups", "relations", "metadata"})
public class GeneticResourceGetDTO extends GeneticResourceGetListDTO {

    protected UserGetDTO publisher;

    @JsonProperty("publication_date")
    protected OffsetDateTime publicationDate;

    @JsonProperty("last_updated_date")
    protected OffsetDateTime lastUpdatedDate;

    protected List<String> synonyms;

    protected List<URI> sources;

    protected URI variety;

    protected URI accession;

    protected List<GeneticResourceGetListDTO> parents;

    @JsonProperty("parents_m")
    protected List<GeneticResourceGetListDTO> parentsM;

    @JsonProperty("parents_f")
    protected List<GeneticResourceGetListDTO> parentsF;

    protected String institute;

    @JsonProperty("production_year")
    protected Integer productionYear;

    protected String description;

    protected URI website;

    @JsonProperty("ncbi_assembly_id")
    protected String ncbiAssemblyId;

    /** Extra properties declared on the type by an ontology extension. */
    protected List<RDFObjectRelationDTO> relations;

    protected Map<String, String> metadata;

    public static GeneticResourceGetDTO fromModel(GeneticResourceModel model) {
        GeneticResourceGetDTO dto = new GeneticResourceGetDTO();
        dto.fill(model);
        dto.publicationDate = model.getPublicationDate();
        dto.lastUpdatedDate = model.getLastUpdateDate();
        dto.synonyms = model.getSynonyms();
        dto.sources = model.getSources() == null ? null : SPARQLResourceModel.getUriList(model.getSources());
        dto.variety = model.getVariety() == null ? null : model.getVariety().getUri();
        dto.accession = model.getAccession() == null ? null : model.getAccession().getUri();
        dto.parents = toList(model.getParents());
        dto.parentsM = toList(model.getParentsM());
        dto.parentsF = toList(model.getParentsF());
        dto.institute = model.getInstitute();
        dto.productionYear = model.getProductionYear();
        dto.description = model.getComment();
        dto.website = model.getWebsite();
        dto.ncbiAssemblyId = model.getNcbiAssemblyId();
        if (model.getRelations() != null && !model.getRelations().isEmpty()) {
            dto.relations = model.getRelations().stream().map(RDFObjectRelationDTO::getDTOFromModel).toList();
        }
        if (model.getMetadata() != null) {
            dto.metadata = model.getMetadata().getAttributes();
        }
        return dto;
    }

    private static List<GeneticResourceGetListDTO> toList(List<GeneticResourceModel> models) {
        return models == null || models.isEmpty() ? null : models.stream().map(GeneticResourceGetListDTO::fromModel).toList();
    }

    public UserGetDTO getPublisher() {
        return publisher;
    }

    public void setPublisher(UserGetDTO publisher) {
        this.publisher = publisher;
    }

    public OffsetDateTime getPublicationDate() {
        return publicationDate;
    }

    public OffsetDateTime getLastUpdatedDate() {
        return lastUpdatedDate;
    }

    public List<String> getSynonyms() {
        return synonyms;
    }

    public List<URI> getSources() {
        return sources;
    }

    public URI getVariety() {
        return variety;
    }

    public URI getAccession() {
        return accession;
    }

    public List<GeneticResourceGetListDTO> getParents() {
        return parents;
    }

    public List<GeneticResourceGetListDTO> getParentsM() {
        return parentsM;
    }

    public List<GeneticResourceGetListDTO> getParentsF() {
        return parentsF;
    }

    public String getInstitute() {
        return institute;
    }

    public Integer getProductionYear() {
        return productionYear;
    }

    public String getDescription() {
        return description;
    }

    public URI getWebsite() {
        return website;
    }

    public String getNcbiAssemblyId() {
        return ncbiAssemblyId;
    }

    public List<RDFObjectRelationDTO> getRelations() {
        return relations;
    }

    public Map<String, String> getMetadata() {
        return metadata;
    }
}
