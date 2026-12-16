//******************************************************************************
//                          GeneticResourceLogicTest.java
// OpenSILEX - Licence AGPL V3.0 - https://www.gnu.org/licenses/agpl-3.0.en.html
// Copyright © INRAE 2026.
//******************************************************************************
package org.opensilex.core.geneticresource.bll;

import org.junit.Before;
import org.junit.Test;
import org.opensilex.core.AbstractMongoIntegrationTest;
import org.opensilex.core.geneticresource.dal.GeneticResourceDAO;
import org.opensilex.core.geneticresource.dal.GeneticResourceModel;
import org.opensilex.core.geneticresource.dal.GeneticResourceSearchFilter;
import org.opensilex.core.ontology.Oeso;
import org.opensilex.core.taxon.dal.TaxonDAO;
import org.opensilex.core.taxon.dal.TaxonModel;
import org.opensilex.security.account.dal.AccountModel;
import org.opensilex.server.exceptions.BadRequestException;
import org.opensilex.server.exceptions.multipleError.MultipleCreateUpdateErrorObject;
import org.opensilex.server.exceptions.multipleError.MultipleErrorListException;
import org.opensilex.server.exceptions.multipleError.MultipleErrorObjectList;
import org.opensilex.sparql.deserializer.SPARQLDeserializers;
import org.opensilex.sparql.model.SPARQLLabel;
import org.opensilex.sparql.model.SPARQLResourceModel;

import java.net.URI;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

/**
 * Checks run before writing genetic resources: technical checks (Java) then biological rules (SHACL).
 */
public class GeneticResourceLogicTest extends AbstractMongoIntegrationTest {

    private static final String NS = "http://test.opensilex.org/";
    private static final URI VINIFERA = URI.create(NS + "taxon/vitis_vinifera");
    private static final URI SYLVESTRIS = URI.create(NS + "taxon/vitis_sylvestris");
    private static final URI COLI = URI.create(NS + "taxon/escherichia_coli");

    private GeneticResourceLogic logic;
    private AccountModel admin;

    @Override
    protected List<Class<? extends SPARQLResourceModel>> getModelsToClean() {
        return List.of(GeneticResourceModel.class, TaxonModel.class);
    }

    @Override
    protected List<String> getCollectionsToClearNames() {
        return List.of(GeneticResourceDAO.ATTRIBUTES_COLLECTION_NAME);
    }

    @Before
    public void init() throws Exception {
        TaxonDAO taxonDAO = new TaxonDAO(getSparqlService());
        taxonDAO.create(taxon(VINIFERA, "Vitis vinifera", Oeso.Plantae.getURI()));
        taxonDAO.create(taxon(SYLVESTRIS, "Vitis sylvestris", Oeso.Plantae.getURI()));
        taxonDAO.create(taxon(COLI, "Escherichia coli", Oeso.Bacteria.getURI()));
        admin = account("admin", true);
        logic = logicFor(admin);
    }

    // ------------------------------------------------------------------ valid writes

    @Test
    public void createSetsThePublisher() throws Exception {
        GeneticResourceModel strain = logic.create(resource(null, "K-12", Oeso.Strain.getURI(), COLI));
        GeneticResourceModel stored = logic.get(strain.getUri(), false);
        assertTrue(SPARQLDeserializers.compareURIs(admin.getUri(), stored.getPublisher()));
    }

    @Test
    public void aBatchCanCiteAResourceOfTheSameBatch() throws Exception {
        GeneticResourceModel variety = resource("variety.syrah", "Syrah", Oeso.Variety.getURI(), VINIFERA);
        GeneticResourceModel accession = resource(null, "Syrah 1", Oeso.Accession.getURI(), VINIFERA);
        accession.setVariety(variety);

        assertEquals(2, logic.upsert(List.of(variety, accession)).size());
    }

    @Test
    public void upsertCreatesAndUpdates() throws Exception {
        GeneticResourceModel existing = logic.create(resource("strain.k12", "K-12", Oeso.Strain.getURI(), COLI));
        existing.setName("K-12 MG1655");
        GeneticResourceModel created = resource(null, "B", Oeso.Strain.getURI(), COLI);

        logic.upsert(List.of(existing, created));

        assertEquals("K-12 MG1655", logic.get(existing.getUri(), false).getName());
        assertEquals("B", logic.get(created.getUri(), false).getName());
    }

    // ------------------------------------------------------------------ technical checks

    @Test
    public void aTaxonTypeIsNotAGeneticResourceType() throws Exception {
        GeneticResourceModel species = resource(null, "Vitis", Oeso.Species.getURI(), VINIFERA);
        assertOnlyError(check(species), species, "is not a genetic resource type");
    }

    @Test
    public void theTaxonMustExist() throws Exception {
        GeneticResourceModel strain = resource(null, "K-12", Oeso.Strain.getURI(), URI.create(NS + "taxon/unknown"));
        assertOnlyError(check(strain), strain, "No taxon found");
    }

    @Test
    public void theLinkedResourcesMustExist() throws Exception {
        GeneticResourceModel accession = resource(null, "Syrah 1", Oeso.Accession.getURI(), VINIFERA);
        accession.setVariety(reference(URI.create(NS + "variety/unknown")));
        assertOnlyError(check(accession), accession, "No genetic resource found");
    }

    @Test
    public void anExistingUriCannotBeCreatedAgain() throws Exception {
        GeneticResourceModel strain = logic.create(resource("strain.k12", "K-12", Oeso.Strain.getURI(), COLI));
        GeneticResourceModel again = resource("strain.k12", "K-12", Oeso.Strain.getURI(), COLI);
        assertOnlyError(check(again), again, "already exists");
        assertFalse("the same resource can be updated", logic.checkBeforeCreateOrUpdate(List.of(strain), true).hasErrors());
    }

    @Test
    public void aUserCannotUpdateThePrivateResourceOfAnother() throws Exception {
        GeneticResourceModel strain = logic.create(resource("strain.k12", "K-12", Oeso.Strain.getURI(), COLI));
        GeneticResourceLogic userLogic = logicFor(account("user", false));
        assertOnlyError(userLogic.checkBeforeCreateOrUpdate(List.of(strain), true), strain, "private resource");
    }

    // ------------------------------------------------------------------ biological rules (SHACL)

    @Test
    public void aStrainCannotBeAttachedToAPlant() throws Exception {
        GeneticResourceModel strain = resource(null, "K-12", Oeso.Strain.getURI(), VINIFERA);
        assertOnlyError(check(strain), strain, "cannot be attached to a plant species");
    }

    @Test
    public void anAccessionHasTheTaxonOfItsStoredVariety() throws Exception {
        GeneticResourceModel variety = logic.create(resource(null, "Syrah", Oeso.Variety.getURI(), VINIFERA));
        GeneticResourceModel accession = resource(null, "Syrah 1", Oeso.Accession.getURI(), SYLVESTRIS);
        accession.setVariety(reference(variety.getUri()));
        assertOnlyError(check(accession), accession, "same taxon as its variety");
    }

    @Test
    public void everyErrorIsReturnedForItsResourceAndNothingIsWritten() throws Exception {
        GeneticResourceModel valid = resource(null, "B", Oeso.Strain.getURI(), COLI);
        GeneticResourceModel wrongKingdom = resource(null, "Syrah", Oeso.Variety.getURI(), COLI);
        GeneticResourceModel noName = resource(null, null, Oeso.Strain.getURI(), COLI);

        MultipleErrorListException exception = assertThrows(MultipleErrorListException.class,
                () -> logic.upsert(List.of(valid, wrongKingdom, noName)));
        @SuppressWarnings("unchecked")
        MultipleErrorObjectList<MultipleCreateUpdateErrorObject, GeneticResourceModel> errors = exception.getMultipleErrorObjectList();
        assertTrue(errorsOf(errors, valid).isEmpty());
        assertContains(errorsOf(errors, wrongKingdom), "plant species");
        assertContains(errorsOf(errors, noName), "name is mandatory");
        assertTrue(logic.getExistingUris(List.of(URI.create(NS + "none"))).isEmpty());
        assertEquals(0, logic.search(new GeneticResourceSearchFilter(), false, false).getTotal());
    }

    // ------------------------------------------------------------------ delete

    @Test
    public void aResourceUsedAsSourceCannotBeDeleted() throws Exception {
        GeneticResourceModel strain = logic.create(resource(null, "K-12", Oeso.Strain.getURI(), COLI));
        GeneticResourceModel assembly = resource(null, "K-12 assembly", Oeso.GenomeAssembly.getURI(), COLI);
        assembly.setSources(List.of(reference(strain.getUri())));
        logic.create(assembly);

        assertThrows(BadRequestException.class, () -> logic.delete(strain.getUri()));
        logic.delete(assembly.getUri());
        logic.delete(strain.getUri());
        assertTrue(logic.getExistingUris(List.of(strain.getUri(), assembly.getUri())).isEmpty());
    }

    // ------------------------------------------------------------------ helpers

    private GeneticResourceLogic logicFor(AccountModel account) {
        return new GeneticResourceLogic(getSparqlService(), getMongoDBService().getServiceV2(), account);
    }

    private MultipleErrorObjectList<MultipleCreateUpdateErrorObject, GeneticResourceModel> check(GeneticResourceModel model) throws Exception {
        return logic.checkBeforeCreateOrUpdate(List.of(model), false);
    }

    private static List<String> errorsOf(MultipleErrorObjectList<MultipleCreateUpdateErrorObject, GeneticResourceModel> errors,
                                         GeneticResourceModel model) {
        return errors.getModelsWithErrorsAsObjects().entrySet().stream()
                .filter(entry -> entry.getKey() == model)
                .flatMap(entry -> entry.getValue().getErrors().stream())
                .toList();
    }

    private static void assertOnlyError(MultipleErrorObjectList<MultipleCreateUpdateErrorObject, GeneticResourceModel> errors,
                                        GeneticResourceModel model, String expected) {
        List<String> messages = errorsOf(errors, model);
        assertEquals("only one error was expected, found: " + messages, 1, messages.size());
        assertContains(messages, expected);
    }

    private static void assertContains(List<String> messages, String expected) {
        assertTrue("expected '" + expected + "' in " + messages, messages.stream().anyMatch(message -> message.contains(expected)));
    }

    private static TaxonModel taxon(URI uri, String name, String kingdom) {
        TaxonModel taxon = new TaxonModel(uri);
        taxon.setType(URI.create(Oeso.Species.getURI()));
        taxon.setLabel(new SPARQLLabel(name, ""));
        taxon.setKingdom(URI.create(kingdom));
        return taxon;
    }

    private static GeneticResourceModel resource(String localName, String name, String type, URI taxon) {
        GeneticResourceModel model = new GeneticResourceModel();
        if (localName != null) {
            model.setUri(URI.create(NS + "id/germplasm/" + localName));
        }
        if (name != null) {
            model.setName(name);
        }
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
}
