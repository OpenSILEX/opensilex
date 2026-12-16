//******************************************************************************
//                          GeneticResourceAPITest.java
// OpenSILEX - Licence AGPL V3.0 - https://www.gnu.org/licenses/agpl-3.0.en.html
// Copyright © INRAE 2026.
//******************************************************************************
package org.opensilex.core.geneticresource.api;

import com.fasterxml.jackson.core.type.TypeReference;
import org.junit.Before;
import org.junit.Test;
import org.opensilex.core.AbstractMongoIntegrationTest;
import org.opensilex.core.geneticresource.dal.GeneticResourceDAO;
import org.opensilex.core.geneticresource.dal.GeneticResourceModel;
import org.opensilex.core.ontology.Oeso;
import org.opensilex.core.ontology.api.RDFObjectRelationDTO;
import org.opensilex.sparql.SPARQLModule;
import org.opensilex.sparql.deserializer.SPARQLDeserializers;
import org.opensilex.sparql.ontology.dal.ClassModel;
import org.opensilex.sparql.ontology.dal.DatatypePropertyModel;
import org.opensilex.sparql.ontology.dal.OntologyDAO;
import org.opensilex.sparql.ontology.dal.OwlRestrictionModel;
import org.opensilex.core.taxon.dal.TaxonDAO;
import org.opensilex.core.taxon.dal.TaxonModel;
import org.opensilex.server.response.PaginatedListResponse;
import org.opensilex.server.response.SingleObjectResponse;
import org.opensilex.sparql.model.SPARQLLabel;
import org.opensilex.sparql.model.SPARQLResourceModel;
import org.opensilex.sparql.response.ResourceTreeDTO;

import javax.ws.rs.core.Response;
import java.net.URI;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * First end-to-end tests of /core/genetic_resources: write, read, search, import with errors, export, types.
 * Access rights and the sharing with /core/germplasm are tested in step 7.
 */
public class GeneticResourceAPITest extends AbstractMongoIntegrationTest {

    private static final String PATH = GeneticResourceAPI.PATH;
    private static final String NS = "http://test.opensilex.org/";
    private static final URI VINIFERA = URI.create(NS + "taxon/vitis_vinifera");
    private static final URI COLI = URI.create(NS + "taxon/escherichia_coli");

    private static final URI STRAIN_PROPERTY = URI.create("vocabulary:testStrainIsolationSource");
    private static boolean strainPropertyDeclared = false;

    private static final TypeReference<SingleObjectResponse<Map<String, Object>>> ONE = new TypeReference<>() {
    };
    private static final TypeReference<PaginatedListResponse<GeneticResourceGetListDTO>> LIST = new TypeReference<>() {
    };

    @Override
    protected List<Class<? extends SPARQLResourceModel>> getModelsToClean() {
        return List.of(GeneticResourceModel.class, TaxonModel.class);
    }

    @Override
    protected List<String> getCollectionsToClearNames() {
        return List.of(GeneticResourceDAO.ATTRIBUTES_COLLECTION_NAME);
    }

    @Before
    public void createTaxa() throws Exception {
        TaxonDAO taxonDAO = new TaxonDAO(getSparqlService());
        taxonDAO.create(taxon(VINIFERA, "Vitis vinifera", Oeso.Plantae.getURI()));
        taxonDAO.create(taxon(COLI, "Escherichia coli", Oeso.Bacteria.getURI()));
    }

    @Test
    public void createThenGetEveryField() throws Exception {
        GeneticResourceCreationDTO strain = dto(null, "K-12", Oeso.Strain.getURI(), COLI);
        strain.setCode("K12");
        strain.setSynonyms(List.of("K12 wild type"));
        strain.setMetadata(Map.of("origin", "lab"));
        URI strainUri = create(strain);

        GeneticResourceCreationDTO assembly = dto(null, "K-12 assembly", Oeso.GenomeAssembly.getURI(), COLI);
        assembly.setSources(List.of(strainUri));
        assembly.setNcbiAssemblyId("GCF_000005845.2");
        URI assemblyUri = create(assembly);

        Map<String, Object> stored = get(strainUri);
        assertEquals("K-12", stored.get("name"));
        assertEquals("K12", stored.get("code"));
        assertEquals("Escherichia coli", stored.get("taxon_name"));
        assertEquals(List.of("K12 wild type"), stored.get("synonyms"));
        assertEquals(Map.of("origin", "lab"), stored.get("metadata"));

        Map<String, Object> storedAssembly = get(assemblyUri);
        assertEquals("GCF_000005845.2", storedAssembly.get("ncbi_assembly_id"));
        assertEquals(1, ((List<?>) storedAssembly.get("sources")).size());
    }

    @Test
    public void createRefusesABiologicalErrorWithItsMessage() throws Exception {
        Response response = getJsonPostResponseAsAdmin(target(PATH), dto(null, "K-12", Oeso.Strain.getURI(), VINIFERA));
        assertEquals(Response.Status.BAD_REQUEST.getStatusCode(), response.getStatus());
        assertTrue(response.readEntity(String.class).contains("cannot be attached to a plant species"));
    }

    @Test
    public void searchByKingdomAndType() throws Exception {
        create(dto(null, "Syrah", Oeso.Variety.getURI(), VINIFERA));
        create(dto(null, "K-12", Oeso.Strain.getURI(), COLI));

        assertEquals(List.of("K-12"), searchNames("kingdom", Oeso.Bacteria.getURI()));
        assertEquals(List.of("Syrah"), searchNames("rdf_type", Oeso.Germplasm.getURI()));
        assertEquals(List.of("K-12", "Syrah"), searchNames("name", ".*"));
    }

    @Test
    public void importReturnsTheErrorsOfEveryLineAndWritesNothing() throws Exception {
        GeneticResourceCreationDTO valid = dto(null, "B", Oeso.Strain.getURI(), COLI);
        GeneticResourceCreationDTO badUri = dto("not a uri", "C", Oeso.Strain.getURI(), COLI);
        GeneticResourceCreationDTO badKingdom = dto(null, "Syrah", Oeso.Variety.getURI(), COLI);

        Response response = getJsonPostResponseAsAdmin(target(PATH + "/import"), List.of(valid, badUri, badKingdom));
        assertEquals(Response.Status.BAD_REQUEST.getStatusCode(), response.getStatus());
        String errors = response.readEntity(String.class);
        assertTrue(errors, errors.contains("Invalid URI format: not a uri"));
        assertTrue(errors, errors.contains("plant species"));
        assertTrue(searchNames("name", ".*").isEmpty());
    }

    @Test
    public void importAVarietyAndItsAccessionInOneBatch() throws Exception {
        GeneticResourceCreationDTO variety = dto(NS + "id/germplasm/variety.syrah", "Syrah", Oeso.Variety.getURI(), VINIFERA);
        GeneticResourceCreationDTO accession = dto(null, "Syrah 1", Oeso.Accession.getURI(), VINIFERA);
        accession.setVariety(URI.create(variety.getUri()));

        Response response = getJsonPostResponseAsAdmin(target(PATH + "/import"), List.of(accession, variety));
        assertEquals(Response.Status.CREATED.getStatusCode(), response.getStatus());
        assertEquals(List.of("Syrah", "Syrah 1"), searchNames("name", ".*"));
    }

    @Test
    public void exportWritesOneLinePerResourceAndOneColumnPerAttribute() throws Exception {
        GeneticResourceCreationDTO strain = dto(null, "K-12", Oeso.Strain.getURI(), COLI);
        strain.setMetadata(Map.of("origin", "lab"));
        URI strainUri = create(strain);
        GeneticResourceCreationDTO assembly = dto(null, "K-12 assembly", Oeso.GenomeAssembly.getURI(), COLI);
        assembly.setSources(List.of(strainUri));
        create(assembly);

        GeneticResourceExportDTO filter = new GeneticResourceExportDTO();
        filter.setKingdom(URI.create(Oeso.Bacteria.getURI()));
        Response response = getOctetPostResponseAsAdmin(target(PATH + "/export"), filter);
        assertEquals(Response.Status.OK.getStatusCode(), response.getStatus());

        List<String> lines = List.of(response.readEntity(String.class).split("\\R"));
        assertEquals(3, lines.size());
        assertTrue(lines.get(0), lines.get(0).startsWith("uri,rdf_type,rdf_type_name,name,"));
        assertTrue(lines.get(0), lines.get(0).endsWith(",groups,origin"));
        String assemblyLine = lines.stream().filter(line -> line.contains("K-12 assembly")).findFirst().orElseThrow();
        assertTrue(assemblyLine, assemblyLine.contains(strainUri.toString().replace("http://opensilex.test/id/", "")));
        String strainLine = lines.stream().filter(line -> line.contains(",K-12,")).findFirst().orElseThrow();
        assertTrue(strainLine, strainLine.endsWith(",lab"));
    }

    @Test
    public void typesAreTheSubClassesOfGeneticResource() throws Exception {
        Response response = getJsonGetResponseAsAdmin(target(PATH + "/types"));
        assertEquals(Response.Status.OK.getStatusCode(), response.getStatus());
        String types = response.readEntity(String.class);
        assertTrue(types.contains(Oeso.Strain.getURI()) || types.contains("vocabulary:Strain"));
        assertTrue(types.contains(Oeso.Variety.getURI()) || types.contains("vocabulary:Variety"));
    }

    @Test
    public void deleteIsRefusedWhileAnotherResourceDerivesFromIt() throws Exception {
        URI strain = create(dto(null, "K-12", Oeso.Strain.getURI(), COLI));
        GeneticResourceCreationDTO assembly = dto(null, "K-12 assembly", Oeso.GenomeAssembly.getURI(), COLI);
        assembly.setSources(List.of(strain));
        URI assemblyUri = create(assembly);

        assertEquals(Response.Status.BAD_REQUEST.getStatusCode(), getDeleteByUriResponse(target(PATH + "/{uri}"), strain.toString()).getStatus());
        assertEquals(Response.Status.OK.getStatusCode(), getDeleteByUriResponse(target(PATH + "/{uri}"), assemblyUri.toString()).getStatus());
        assertEquals(Response.Status.OK.getStatusCode(), getDeleteByUriResponse(target(PATH + "/{uri}"), strain.toString()).getStatus());
    }


    @Test
    public void anExtraPropertyDeclaredOnTheTypeIsSavedAndReadBack() throws Exception {
        declareStrainProperty();
        GeneticResourceCreationDTO strain = dto(null, "K-12", Oeso.Strain.getURI(), COLI);
        strain.setRelations(List.of(new RDFObjectRelationDTO(STRAIN_PROPERTY, "soil", false)));
        URI uri = create(strain);

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> relations = (List<Map<String, Object>>) get(uri).get("relations");
        assertEquals(1, relations.size());
        assertTrue(SPARQLDeserializers.compareURIs(STRAIN_PROPERTY.toString(), relations.get(0).get("property").toString()));
        assertEquals("soil", relations.get(0).get("value"));
    }

    @Test
    public void anExtraPropertyNotDeclaredOnTheTypeIsRefused() throws Exception {
        declareStrainProperty();
        GeneticResourceCreationDTO variety = dto(null, "Syrah", Oeso.Variety.getURI(), VINIFERA);
        variety.setRelations(List.of(new RDFObjectRelationDTO(STRAIN_PROPERTY, "soil", false)));

        Response response = getJsonPostResponseAsAdmin(target(PATH), variety);
        assertEquals(Response.Status.BAD_REQUEST.getStatusCode(), response.getStatus());
        String errors = response.readEntity(String.class);
        assertTrue(errors, errors.contains("Invalid relation value"));
    }

    @Test
    public void aPropertyWithItsOwnFieldIsRefusedInRelations() throws Exception {
        GeneticResourceCreationDTO strain = dto(null, "K-12", Oeso.Strain.getURI(), COLI);
        strain.setRelations(List.of(new RDFObjectRelationDTO(URI.create(Oeso.fromGeneticResource.getURI()), NS + "any", false)));

        Response response = getJsonPostResponseAsAdmin(target(PATH + "/import"), List.of(strain));
        assertEquals(Response.Status.BAD_REQUEST.getStatusCode(), response.getStatus());
        String errors = response.readEntity(String.class);
        assertTrue(errors, errors.contains("has its own field"));
        assertTrue(searchNames("name", ".*").isEmpty());
    }

    /**
     * Declares, once, a text property on the Strain type, as an ontology extension would (property + OWL restriction).
     */
    private void declareStrainProperty() throws Exception {
        if (strainPropertyDeclared) {
            return;
        }
        OntologyDAO ontologyDAO = new OntologyDAO(getSparqlService());
        ClassModel strain = new ClassModel();
        strain.setUri(URI.create(Oeso.Strain.getURI()));
        URI range = URI.create("xsd:string");

        DatatypePropertyModel property = new DatatypePropertyModel();
        property.setUri(STRAIN_PROPERTY);
        property.setLabel(SPARQLLabel.fromMap(Map.of("en", "isolation source")));
        property.setDomain(strain);
        property.setRange(range);
        ontologyDAO.createDataProperty(property);
        SPARQLModule.getOntologyStoreInstance().reload();

        OwlRestrictionModel restriction = new OwlRestrictionModel();
        restriction.setDomain(strain);
        restriction.setOnProperty(STRAIN_PROPERTY);
        restriction.setOnDataRange(range);
        restriction.setMinQualifiedCardinality(0);
        restriction.setMaxQualifiedCardinality(1);
        ontologyDAO.addClassPropertyRestriction(strain.getUri(), restriction, "en");
        SPARQLModule.getOntologyStoreInstance().reload();
        strainPropertyDeclared = true;
    }


    private static GeneticResourceCreationDTO dto(String uri, String name, String type, URI taxon) {
        GeneticResourceCreationDTO dto = new GeneticResourceCreationDTO();
        dto.setUri(uri);
        dto.setName(name);
        dto.setRdfType(URI.create(type));
        dto.setTaxon(taxon);
        return dto;
    }

    private URI create(GeneticResourceCreationDTO dto) throws Exception {
        Response response = getJsonPostResponseAsAdmin(target(PATH), dto);
        if (response.getStatus() != Response.Status.CREATED.getStatusCode()) {
            throw new AssertionError("creation refused: " + response.readEntity(String.class));
        }
        return extractUriFromResponse(response);
    }

    private Map<String, Object> get(URI uri) throws Exception {
        Response response = getJsonGetByUriResponseAsAdmin(target(PATH + "/{uri}"), uri.toString());
        assertEquals(Response.Status.OK.getStatusCode(), response.getStatus());
        return readResponse(response, ONE).getResult();
    }

    private List<String> searchNames(String param, String value) throws Exception {
        Map<String, Object> params = new HashMap<>();
        params.put(param, value);
        List<GeneticResourceGetListDTO> results = getSearchResultsAsAdmin(PATH, params, LIST);
        return results.stream().map(GeneticResourceGetListDTO::getName).sorted().toList();
    }

    private static TaxonModel taxon(URI uri, String name, String kingdom) {
        TaxonModel taxon = new TaxonModel(uri);
        taxon.setType(URI.create(Oeso.Species.getURI()));
        taxon.setLabel(new SPARQLLabel(name, ""));
        taxon.setKingdom(URI.create(kingdom));
        return taxon;
    }
}
