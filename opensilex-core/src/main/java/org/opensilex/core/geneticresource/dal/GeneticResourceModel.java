//******************************************************************************
//                          GeneticResourceModel.java
// OpenSILEX - Licence AGPL V3.0 - https://www.gnu.org/licenses/agpl-3.0.en.html
// Copyright © INRAE 2026.
//******************************************************************************
package org.opensilex.core.geneticresource.dal;

import org.apache.jena.sparql.vocabulary.FOAF;
import org.apache.jena.vocabulary.RDFS;
import org.apache.jena.vocabulary.SKOS;
import org.opensilex.core.ontology.Oeso;
import org.opensilex.core.taxon.dal.TaxonModel;
import org.opensilex.security.authentication.SecurityOntology;
import org.opensilex.security.group.dal.GroupModel;
import org.opensilex.sparql.annotations.SPARQLIgnore;
import org.opensilex.sparql.annotations.SPARQLProperty;
import org.opensilex.sparql.annotations.SPARQLResource;
import org.opensilex.sparql.model.SPARQLLabel;
import org.opensilex.sparql.model.SPARQLNamedResourceModel;
import org.opensilex.uri.generation.ClassURIGenerator;

import java.net.URI;
import java.util.List;

/**
 * A genetic resource of any kingdom.
 * <p>
 * Stored in the genetic resource graph with the same properties as the germplasms: a germplasm is a genetic resource,
 * so the germplasm service and the genetic resource service read and write the same data.
 * A species is not a genetic resource: it is a taxon ({@link TaxonModel}), linked with {@link Oeso#hasTaxon}.
 */
@SPARQLResource(
        ontology = Oeso.class,
        resource = "GeneticResource",
        graph = GeneticResourceModel.GRAPH,
        prefix = "genetic-resource"
)
public class GeneticResourceModel extends SPARQLNamedResourceModel<GeneticResourceModel> implements ClassURIGenerator<GeneticResourceModel> {

    /** Same graph as the germplasms (formerly "germplasm"); the taxa have their own graph ({@link TaxonModel#GRAPH}). */
    public static final String GRAPH = "genetic-resource";

    @SPARQLIgnore
    protected String name;

    @SPARQLProperty(ontology = RDFS.class, property = "label", required = true)
    protected SPARQLLabel label;
    public static final String LABEL_FIELD = "label";

    @SPARQLProperty(ontology = Oeso.class, property = "hasCode")
    private String code;
    public static final String CODE_FIELD = "code";

    @SPARQLProperty(ontology = Oeso.class, property = "hasTaxon")
    private TaxonModel taxon;
    public static final String TAXON_FIELD = "taxon";

    /**
     * Generic derivation link (for example a genome assembly from a strain).
     * fromVariety, fromAccession and the parent links are its sub-properties, kept in their own fields.
     */
    @SPARQLProperty(ontology = Oeso.class, property = "fromGeneticResource")
    private List<GeneticResourceModel> sources;
    public static final String SOURCE_FIELD = "sources";

    @SPARQLProperty(ontology = Oeso.class, property = "fromVariety")
    private GeneticResourceModel variety;
    public static final String VARIETY_FIELD = "variety";

    /**
     * Inverse property defined for ensuring proper update with "ignoreUpdateIfNull".
     */
    @SPARQLProperty(ontology = Oeso.class, property = "fromVariety", inverse = true, ignoreUpdateIfNull = true)
    private List<GeneticResourceModel> varietyChildren;

    @SPARQLProperty(ontology = Oeso.class, property = "fromAccession")
    private GeneticResourceModel accession;
    public static final String ACCESSION_FIELD = "accession";

    /**
     * Inverse property defined for ensuring proper update with "ignoreUpdateIfNull".
     */
    @SPARQLProperty(ontology = Oeso.class, property = "fromAccession", inverse = true, ignoreUpdateIfNull = true)
    private List<GeneticResourceModel> accessionChildren;

    @SPARQLProperty(ontology = RDFS.class, property = "comment")
    private String comment;

    @SPARQLProperty(ontology = Oeso.class, property = "fromInstitute")
    private String institute;
    public static final String INSTITUTE_FIELD = "institute";

    @SPARQLProperty(ontology = Oeso.class, property = "hasProductionYear")
    private Integer productionYear;
    public static final String PRODUCTION_YEAR_FIELD = "productionYear";

    @SPARQLProperty(ontology = SKOS.class, property = "altLabel")
    private List<String> synonyms;
    public static final String SYNONYM_FIELD = "synonyms";

    @SPARQLProperty(ontology = Oeso.class, property = "hasParentGeneticResource")
    private List<GeneticResourceModel> parents;
    public static final String PARENT_VAR = "parent";

    @SPARQLProperty(ontology = Oeso.class, property = "hasParentGermplasmM")
    private List<GeneticResourceModel> parentsM;
    public static final String PARENT_M_VAR = "parentM";

    @SPARQLProperty(ontology = Oeso.class, property = "hasParentGermplasmF")
    private List<GeneticResourceModel> parentsF;
    public static final String PARENT_F_VAR = "parentF";

    @SPARQLProperty(ontology = FOAF.class, property = "homepage")
    private URI website;

    /** NCBI assembly accession (GCA_ or GCF_), for a genome assembly. */
    @SPARQLProperty(ontology = Oeso.class, property = "hasNCBIRefSeqAssemblyID")
    private String ncbiAssemblyId;
    public static final String NCBI_ASSEMBLY_ID_FIELD = "ncbiAssemblyId";

    @SPARQLIgnore
    private GeneticResourceMetadataModel metadata;

    @SPARQLProperty(ontology = Oeso.class, property = "isPublic")
    private Boolean isPublic;
    public static final String IS_PUBLIC_FIELD = "isPublic";

    @SPARQLProperty(ontology = SecurityOntology.class, property = "hasGroup")
    private List<GroupModel> groups;
    public static final String GROUP_FIELD = "groups";

    /**
     * @return a light copy (URI, name, type), used for the nested resources (parents)
     */
    public static GeneticResourceModel fromSPARQLNamedResourceModel(SPARQLNamedResourceModel<?> resource) {
        GeneticResourceModel model = new GeneticResourceModel();
        if (resource.getUri() != null) {
            model.setUri(resource.getUri());
        }
        if (resource.getName() != null) {
            model.setName(resource.getName());
        }
        if (resource.getType() != null) {
            model.setType(resource.getType());
        }
        if (resource.getTypeLabel() != null) {
            model.setTypeLabel(resource.getTypeLabel());
        }
        return model;
    }

    public SPARQLLabel getLabel() {
        return label;
    }

    public void setLabel(SPARQLLabel label) {
        this.label = label;
    }

    @Override
    public String getName() {
        return label == null ? null : label.getDefaultValue();
    }

    /**
     * Sets the default value of the label. The label needs a default language (empty if none), else it is not written.
     */
    @Override
    public void setName(String name) {
        super.setName(name);
        if (label == null) {
            label = new SPARQLLabel(name, "");
        } else {
            label.setDefaultValue(name);
            if (label.getDefaultLang() == null) {
                label.setDefaultLang("");
            }
        }
    }

    public String getCode() {
        return code;
    }

    public void setCode(String code) {
        this.code = code;
    }

    public TaxonModel getTaxon() {
        return taxon;
    }

    public void setTaxon(TaxonModel taxon) {
        this.taxon = taxon;
    }

    public List<GeneticResourceModel> getSources() {
        return sources;
    }

    public void setSources(List<GeneticResourceModel> sources) {
        this.sources = sources;
    }

    public GeneticResourceModel getVariety() {
        return variety;
    }

    public void setVariety(GeneticResourceModel variety) {
        this.variety = variety;
    }

    public List<GeneticResourceModel> getVarietyChildren() {
        return varietyChildren;
    }

    public void setVarietyChildren(List<GeneticResourceModel> varietyChildren) {
        this.varietyChildren = varietyChildren;
    }

    public GeneticResourceModel getAccession() {
        return accession;
    }

    public void setAccession(GeneticResourceModel accession) {
        this.accession = accession;
    }

    public List<GeneticResourceModel> getAccessionChildren() {
        return accessionChildren;
    }

    public void setAccessionChildren(List<GeneticResourceModel> accessionChildren) {
        this.accessionChildren = accessionChildren;
    }

    public String getComment() {
        return comment;
    }

    public void setComment(String comment) {
        this.comment = comment;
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

    public List<String> getSynonyms() {
        return synonyms;
    }

    public void setSynonyms(List<String> synonyms) {
        this.synonyms = synonyms;
    }

    public List<GeneticResourceModel> getParents() {
        return parents;
    }

    public void setParents(List<GeneticResourceModel> parents) {
        this.parents = parents;
    }

    public List<GeneticResourceModel> getParentsM() {
        return parentsM;
    }

    public void setParentsM(List<GeneticResourceModel> parentsM) {
        this.parentsM = parentsM;
    }

    public List<GeneticResourceModel> getParentsF() {
        return parentsF;
    }

    public void setParentsF(List<GeneticResourceModel> parentsF) {
        this.parentsF = parentsF;
    }

    public URI getWebsite() {
        return website;
    }

    public String getNcbiAssemblyId() {
        return ncbiAssemblyId;
    }

    public void setNcbiAssemblyId(String ncbiAssemblyId) {
        this.ncbiAssemblyId = ncbiAssemblyId;
    }

    public void setWebsite(URI website) {
        this.website = website;
    }

    public GeneticResourceMetadataModel getMetadata() {
        return metadata;
    }

    public void setMetadata(GeneticResourceMetadataModel metadata) {
        this.metadata = metadata;
    }

    public Boolean getIsPublic() {
        return isPublic;
    }

    public void setIsPublic(Boolean isPublic) {
        this.isPublic = isPublic;
    }

    public List<GroupModel> getGroups() {
        return groups;
    }

    public void setGroups(List<GroupModel> groups) {
        this.groups = groups;
    }

    /**
     * URI: {prefix}/{type}.{name}, like the germplasms (for example germplasm/strain.k_12).
     */
    @Override
    public String[] getInstancePathSegments(GeneticResourceModel instance) {
        String type = "";
        if (instance.getType() != null) {
            if (instance.getType().getFragment() != null) {
                type = instance.getType().getFragment();
            } else if (instance.getType().getSchemeSpecificPart() != null) {
                type = instance.getType().getSchemeSpecificPart();
            }
        }
        return type.isEmpty()
                ? new String[]{instance.getName()}
                : new String[]{type, instance.getName()};
    }
}
