//******************************************************************************
//                          GeneticResourceSearchFilter.java
// OpenSILEX - Licence AGPL V3.0 - https://www.gnu.org/licenses/agpl-3.0.en.html
// Copyright © INRAE 2026.
//******************************************************************************
package org.opensilex.core.geneticresource.dal;

import org.opensilex.security.account.dal.AccountModel;
import org.opensilex.sparql.service.SearchFilter;

import java.net.URI;
import java.util.List;

/**
 * Criteria of a genetic resource search. Every criterion is optional; they are combined with AND.
 */
public class GeneticResourceSearchFilter extends SearchFilter {

    /** Regex on the URI. */
    private String uri;
    /** Type, sub-types included (for example Germplasm gives varieties, accessions and lots). */
    private URI type;
    /** Regex on the name and the synonyms. */
    private String name;
    /** Regex on the code. */
    private String code;
    private URI taxon;
    private URI kingdom;
    private URI variety;
    private URI accession;
    /** Resources derived from this one (fromGeneticResource and its sub-properties, the parents included). */
    private URI source;
    /** Regex on the institute. */
    private String institute;
    private Integer productionYear;
    /** Resources used by a scientific object of this experiment. */
    private URI experiment;
    /** MongoDB filter on the attributes, as a JSON document. */
    private String metadata;
    private List<URI> uris;
    /** Germplasm group containing the resources. */
    private URI group;
    private List<URI> parents;
    private List<URI> parentsM;
    private List<URI> parentsF;
    private Boolean isPublic;
    /** User whose access rights filter the results (none for an admin). */
    private AccountModel user;

    public String getUri() {
        return uri;
    }

    public GeneticResourceSearchFilter setUri(String uri) {
        this.uri = uri;
        return this;
    }

    public URI getType() {
        return type;
    }

    public GeneticResourceSearchFilter setType(URI type) {
        this.type = type;
        return this;
    }

    public String getName() {
        return name;
    }

    public GeneticResourceSearchFilter setName(String name) {
        this.name = name;
        return this;
    }

    public String getCode() {
        return code;
    }

    public GeneticResourceSearchFilter setCode(String code) {
        this.code = code;
        return this;
    }

    public URI getTaxon() {
        return taxon;
    }

    public GeneticResourceSearchFilter setTaxon(URI taxon) {
        this.taxon = taxon;
        return this;
    }

    public URI getKingdom() {
        return kingdom;
    }

    public GeneticResourceSearchFilter setKingdom(URI kingdom) {
        this.kingdom = kingdom;
        return this;
    }

    public URI getVariety() {
        return variety;
    }

    public GeneticResourceSearchFilter setVariety(URI variety) {
        this.variety = variety;
        return this;
    }

    public URI getAccession() {
        return accession;
    }

    public GeneticResourceSearchFilter setAccession(URI accession) {
        this.accession = accession;
        return this;
    }

    public URI getSource() {
        return source;
    }

    public GeneticResourceSearchFilter setSource(URI source) {
        this.source = source;
        return this;
    }

    public String getInstitute() {
        return institute;
    }

    public GeneticResourceSearchFilter setInstitute(String institute) {
        this.institute = institute;
        return this;
    }

    public Integer getProductionYear() {
        return productionYear;
    }

    public GeneticResourceSearchFilter setProductionYear(Integer productionYear) {
        this.productionYear = productionYear;
        return this;
    }

    public URI getExperiment() {
        return experiment;
    }

    public GeneticResourceSearchFilter setExperiment(URI experiment) {
        this.experiment = experiment;
        return this;
    }

    public String getMetadata() {
        return metadata;
    }

    public GeneticResourceSearchFilter setMetadata(String metadata) {
        this.metadata = metadata;
        return this;
    }

    public List<URI> getUris() {
        return uris;
    }

    public GeneticResourceSearchFilter setUris(List<URI> uris) {
        this.uris = uris;
        return this;
    }

    public URI getGroup() {
        return group;
    }

    public GeneticResourceSearchFilter setGroup(URI group) {
        this.group = group;
        return this;
    }

    public List<URI> getParents() {
        return parents;
    }

    public GeneticResourceSearchFilter setParents(List<URI> parents) {
        this.parents = parents;
        return this;
    }

    public List<URI> getParentsM() {
        return parentsM;
    }

    public GeneticResourceSearchFilter setParentsM(List<URI> parentsM) {
        this.parentsM = parentsM;
        return this;
    }

    public List<URI> getParentsF() {
        return parentsF;
    }

    public GeneticResourceSearchFilter setParentsF(List<URI> parentsF) {
        this.parentsF = parentsF;
        return this;
    }

    public Boolean getIsPublic() {
        return isPublic;
    }

    public GeneticResourceSearchFilter setIsPublic(Boolean isPublic) {
        this.isPublic = isPublic;
        return this;
    }

    public AccountModel getUser() {
        return user;
    }

    public GeneticResourceSearchFilter setUser(AccountModel user) {
        this.user = user;
        return this;
    }
}
