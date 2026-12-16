//******************************************************************************
//                          GeneticResourceDAOTest.java
// OpenSILEX - Licence AGPL V3.0 - https://www.gnu.org/licenses/agpl-3.0.en.html
// Copyright © INRAE 2026.
//******************************************************************************
package org.opensilex.core.geneticresource.dal;

import org.apache.jena.arq.querybuilder.UpdateBuilder;
import org.junit.Before;
import org.junit.Test;
import org.opensilex.core.AbstractMongoIntegrationTest;
import org.opensilex.core.germplasm.dal.GermplasmDAO;
import org.opensilex.core.germplasm.dal.GermplasmMetadataModel;
import org.opensilex.core.germplasm.dal.GermplasmModel;
import org.opensilex.core.ontology.Oeso;
import org.opensilex.core.taxon.dal.TaxonDAO;
import org.opensilex.core.taxon.dal.TaxonModel;
import org.opensilex.security.account.dal.AccountModel;
import org.opensilex.security.authentication.ForbiddenURIAccessException;
import org.opensilex.sparql.deserializer.SPARQLDeserializers;
import org.opensilex.sparql.model.SPARQLLabel;
import org.opensilex.sparql.model.SPARQLResourceModel;

import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

/**
 * Data access of the genetic resources: RDF and MongoDB attributes, search filters, access rights,
 * and the sharing of the same data with the germplasm service.
 */
public class GeneticResourceDAOTest extends AbstractMongoIntegrationTest {

    private static final String NS = "http://test.opensilex.org/";
    private static final URI VINIFERA = URI.create(NS + "taxon/vitis_vinifera");
    private static final URI COLI = URI.create(NS + "taxon/escherichia_coli");

    private GeneticResourceDAO dao;
    private AccountModel admin;
    private AccountModel user;

    @Override
    protected List<Class<? extends SPARQLResourceModel>> getModelsToClean() {
        // taxa, germplasms and genetic resources share the germplasm graph
        return List.of(GeneticResourceModel.class, TaxonModel.class);
    }

    @Override
    protected List<String> getCollectionsToClearNames() {
        return List.of(GeneticResourceDAO.ATTRIBUTES_COLLECTION_NAME);
    }

    @Before
    public void init() throws Exception {
        dao = new GeneticResourceDAO(getSparqlService(), getMongoDBService().getServiceV2());
        TaxonDAO taxonDAO = new TaxonDAO(getSparqlService());
        taxonDAO.create(taxon(VINIFERA, "Vitis vinifera", Oeso.Plantae.getURI()));
        taxonDAO.create(taxon(COLI, "Escherichia coli", Oeso.Bacteria.getURI()));
        admin = account("admin", true);
        user = account("user", false);
    }


    @Test
    public void createAndGetWithAttributes() throws Exception {
        GeneticResourceModel strain = resource("K-12", Oeso.Strain.getURI(), COLI);
        strain.setCode("K12");
        strain.setMetadata(new GeneticResourceMetadataModel(Map.of("origin", "lab")));
        dao.create(strain);

        GeneticResourceModel stored = dao.get(strain.getUri(), admin, false);
        assertEquals("K-12", stored.getName());
        assertEquals("K12", stored.getCode());
        assertTrue(SPARQLDeserializers.compareURIs(COLI, stored.getTaxon().getUri()));
        assertEquals(Map.of("origin", "lab"), stored.getMetadata().getAttributes());
    }

    @Test
    public void updateReplacesTheAttributesAndDeleteRemovesEverything() throws Exception {
        GeneticResourceModel strain = resource("K-12", Oeso.Strain.getURI(), COLI);
        strain.setMetadata(new GeneticResourceMetadataModel(Map.of("origin", "lab")));
        dao.create(strain);

        strain.setName("K-12 MG1655");
        strain.setMetadata(null);
        dao.update(strain, admin);
        GeneticResourceModel stored = dao.get(strain.getUri(), admin, false);
        assertEquals("K-12 MG1655", stored.getName());
        assertNull("attributes not given on update are removed", stored.getMetadata());

        dao.delete(strain.getUri(), admin);
        assertTrue(dao.checkExistence(List.of(strain.getUri())).isEmpty());
    }

    @Test
    public void parentsAreLoadedWithNestedObjects() throws Exception {
        GeneticResourceModel mother = dao.create(resource("Mother", Oeso.Variety.getURI(), VINIFERA));
        GeneticResourceModel father = dao.create(resource("Father", Oeso.Variety.getURI(), VINIFERA));
        GeneticResourceModel child = resource("Child", Oeso.Variety.getURI(), VINIFERA);
        child.setParentsF(List.of(reference(mother.getUri())));
        child.setParentsM(List.of(reference(father.getUri())));
        dao.create(child);

        GeneticResourceModel stored = dao.get(child.getUri(), admin, true);
        assertEquals("Mother", stored.getParentsF().get(0).getName());
        assertEquals("Father", stored.getParentsM().get(0).getName());
    }


    @Test
    public void searchByTypeIncludesTheSubTypesAndNeverReturnsTaxa() throws Exception {
        GeneticResourceModel variety = dao.create(resource("Syrah", Oeso.Variety.getURI(), VINIFERA));
        GeneticResourceModel lot = dao.create(resource("Lot 1", Oeso.SeedLot.getURI(), VINIFERA));
        GeneticResourceModel strain = dao.create(resource("K-12", Oeso.Strain.getURI(), COLI));

        assertEquals(uris(variety, lot, strain), search(new GeneticResourceSearchFilter()));
        assertEquals(uris(variety, lot), search(new GeneticResourceSearchFilter().setType(URI.create(Oeso.Germplasm.getURI()))));
        assertEquals(uris(lot), search(new GeneticResourceSearchFilter().setType(URI.create(Oeso.PlantMaterialLot.getURI()))));
    }

    @Test
    public void searchByTaxonAndKingdom() throws Exception {
        GeneticResourceModel variety = dao.create(resource("Syrah", Oeso.Variety.getURI(), VINIFERA));
        GeneticResourceModel strain = dao.create(resource("K-12", Oeso.Strain.getURI(), COLI));

        assertEquals(uris(variety), search(new GeneticResourceSearchFilter().setTaxon(VINIFERA)));
        assertEquals(uris(strain), search(new GeneticResourceSearchFilter().setKingdom(URI.create(Oeso.Bacteria.getURI()))));
    }

    @Test
    public void searchByNameSynonymAndCode() throws Exception {
        GeneticResourceModel variety = resource("Syrah", Oeso.Variety.getURI(), VINIFERA);
        variety.setSynonyms(List.of("Shiraz"));
        variety.setCode("SYR-01");
        dao.create(variety);
        dao.create(resource("Merlot", Oeso.Variety.getURI(), VINIFERA));

        assertEquals(uris(variety), search(new GeneticResourceSearchFilter().setName("shiraz")));
        assertEquals(uris(variety), search(new GeneticResourceSearchFilter().setCode("SYR")));
    }

    @Test
    public void searchBySourceFollowsEveryDerivationLink() throws Exception {
        GeneticResourceModel variety = dao.create(resource("Syrah", Oeso.Variety.getURI(), VINIFERA));
        GeneticResourceModel accession = resource("Syrah 1", Oeso.Accession.getURI(), VINIFERA);
        accession.setVariety(variety);
        dao.create(accession);
        GeneticResourceModel strain = dao.create(resource("K-12", Oeso.Strain.getURI(), COLI));
        GeneticResourceModel assembly = resource("K-12 assembly", Oeso.GenomeAssembly.getURI(), COLI);
        assembly.setSources(List.of(strain));
        dao.create(assembly);

        assertEquals(uris(accession), search(new GeneticResourceSearchFilter().setSource(variety.getUri())));
        assertEquals(uris(assembly), search(new GeneticResourceSearchFilter().setSource(strain.getUri())));
        assertTrue("a variety used by an accession cannot be deleted", dao.isLinkedToSth(variety.getUri()));
        assertFalse(dao.isLinkedToSth(accession.getUri()));
    }

    @Test
    public void aResourceCitedByAScientificObjectCannotBeDeleted() throws Exception {
        GeneticResourceModel strain = dao.create(resource("K-12", Oeso.Strain.getURI(), COLI));
        assertFalse(dao.isLinkedToSth(strain.getUri()));

        // the scientific object lives in the graph of its experiment
        URI experimentGraph = URI.create(NS + "experiment/xp1");
        getSparqlService().executeUpdateQuery(new UpdateBuilder().addInsert(
                SPARQLDeserializers.nodeURI(experimentGraph),
                SPARQLDeserializers.nodeURI(URI.create(NS + "so/plot1")),
                Oeso.hasGeneticResource,
                SPARQLDeserializers.nodeURI(strain.getUri())));
        try {
            assertTrue(dao.isLinkedToSth(strain.getUri()));
        } finally {
            getSparqlService().clearGraph(experimentGraph);
        }
    }

    @Test
    public void searchByAttributes() throws Exception {
        GeneticResourceModel strain = resource("K-12", Oeso.Strain.getURI(), COLI);
        strain.setMetadata(new GeneticResourceMetadataModel(Map.of("origin", "lab")));
        dao.create(strain);
        dao.create(resource("B", Oeso.Strain.getURI(), COLI));

        assertEquals(uris(strain), search(new GeneticResourceSearchFilter().setMetadata("{origin:\"lab\"}")));
    }


    @Test
    public void aUserSeesPublicResourcesAndHisOwn() throws Exception {
        GeneticResourceModel publicOne = resource("Public", Oeso.Strain.getURI(), COLI);
        publicOne.setIsPublic(true);
        dao.create(publicOne);
        GeneticResourceModel privateOne = dao.create(resource("Private", Oeso.Strain.getURI(), COLI));
        GeneticResourceModel own = resource("Own", Oeso.Strain.getURI(), COLI);
        own.setPublisher(user.getUri());
        dao.create(own);

        assertEquals(uris(publicOne, own), search(new GeneticResourceSearchFilter().setUser(user)));
        assertEquals(Set.of(SPARQLDeserializers.formatURI(privateOne.getUri())),
                dao.getUnauthorizedResources(List.of(publicOne.getUri(), privateOne.getUri(), own.getUri()), user));
        assertThrows(ForbiddenURIAccessException.class, () -> dao.get(privateOne.getUri(), user, false));
        assertNotNull(dao.get(own.getUri(), user, false));
    }


    @Test
    public void aGermplasmIsAGeneticResourceWithItsAttributes() throws Exception {
        GermplasmModel variety = new GermplasmModel();
        variety.setType(URI.create(Oeso.Variety.getURI()));
        // as the germplasm service does (GermplasmCreationDTO.newModel)
        variety.setLabel(new SPARQLLabel("Syrah", ""));
        variety.setSpecies(new TaxonModel(VINIFERA));
        variety.setMetadata(new GermplasmMetadataModel(Map.of("color", "black")));
        new GermplasmDAO(getSparqlService(), getMongoDBService()).create(variety);

        GeneticResourceModel resource = dao.get(variety.getUri(), admin, false);
        assertEquals("Syrah", resource.getName());
        assertTrue(SPARQLDeserializers.compareURIs(VINIFERA, resource.getTaxon().getUri()));
        assertEquals(Map.of("color", "black"), resource.getMetadata().getAttributes());
    }

    @Test
    public void aPlantGeneticResourceIsAGermplasm() throws Exception {
        GeneticResourceModel variety = resource("Syrah", Oeso.Variety.getURI(), VINIFERA);
        variety.setMetadata(new GeneticResourceMetadataModel(Map.of("color", "black")));
        dao.create(variety);

        GermplasmModel germplasm = new GermplasmDAO(getSparqlService(), getMongoDBService()).get(variety.getUri(), admin, false);
        assertEquals("Syrah", germplasm.getName());
        assertTrue(SPARQLDeserializers.compareURIs(VINIFERA, germplasm.getSpecies().getUri()));
        assertEquals(Map.of("color", "black"), germplasm.getMetadata().getAttributes());
    }


    private static TaxonModel taxon(URI uri, String name, String kingdom) {
        TaxonModel taxon = new TaxonModel(uri);
        taxon.setType(URI.create(Oeso.Species.getURI()));
        taxon.setLabel(new SPARQLLabel(name, ""));
        taxon.setKingdom(URI.create(kingdom));
        return taxon;
    }

    private static GeneticResourceModel resource(String name, String type, URI taxon) {
        GeneticResourceModel model = new GeneticResourceModel();
        model.setName(name);
        model.setType(URI.create(type));
        model.setTaxon(new TaxonModel(taxon));
        return model;
    }

    private static GeneticResourceModel reference(URI uri) {
        GeneticResourceModel model = new GeneticResourceModel();
        model.setUri(uri);
        return model;
    }

    private static AccountModel account(String name, boolean isAdmin) {
        AccountModel account = new AccountModel();
        account.setUri(URI.create(NS + "account/" + name));
        account.setAdmin(isAdmin);
        account.setLanguage("en");
        return account;
    }

    private Set<URI> search(GeneticResourceSearchFilter filter) throws Exception {
        filter.setPageSize(0);
        return dao.search(filter, false, false).getList().stream()
                .map(SPARQLResourceModel::getUri)
                .map(SPARQLDeserializers::formatURI)
                .collect(Collectors.toSet());
    }

    private static Set<URI> uris(GeneticResourceModel... models) {
        return java.util.Arrays.stream(models)
                .map(SPARQLResourceModel::getUri)
                .map(SPARQLDeserializers::formatURI)
                .collect(Collectors.toSet());
    }
}
