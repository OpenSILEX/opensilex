//******************************************************************************
//                          GeneticResourceShaclValidatorTest.java
// OpenSILEX - Licence AGPL V3.0 - https://www.gnu.org/licenses/agpl-3.0.en.html
// Copyright © INRAE 2026.
//******************************************************************************
package org.opensilex.core.geneticresource.bll.validation;

import org.eclipse.rdf4j.model.IRI;
import org.eclipse.rdf4j.model.Model;
import org.eclipse.rdf4j.model.Resource;
import org.eclipse.rdf4j.model.ValueFactory;
import org.eclipse.rdf4j.model.impl.LinkedHashModel;
import org.eclipse.rdf4j.model.impl.SimpleValueFactory;
import org.eclipse.rdf4j.model.vocabulary.RDF;
import org.eclipse.rdf4j.model.vocabulary.RDFS;
import org.junit.Before;
import org.junit.Test;
import org.opensilex.core.germplasm.dal.GermplasmModel;
import org.opensilex.core.ontology.Oeso;
import org.opensilex.core.taxon.dal.TaxonDAO;
import org.opensilex.core.taxon.dal.TaxonModel;
import org.opensilex.integration.test.security.AbstractSecurityIntegrationTest;
import org.opensilex.sparql.model.SPARQLLabel;
import org.opensilex.sparql.model.SPARQLResourceModel;

import java.net.URI;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * Biological rules of genetic resources (SHACL shapes), checked on resources described in RDF.
 * The taxa, and the sources already stored, are read from the triplestore by the validator.
 */
public class GeneticResourceShaclValidatorTest extends AbstractSecurityIntegrationTest {

    private static final String NS = "http://test.opensilex.org/";
    private static final ValueFactory VF = SimpleValueFactory.getInstance();

    private static final URI VINIFERA = URI.create(NS + "taxon/vitis_vinifera");
    private static final URI VITIS = URI.create(NS + "taxon/vitis");
    private static final URI SYLVESTRIS = URI.create(NS + "taxon/vitis_sylvestris");
    private static final URI COLI = URI.create(NS + "taxon/escherichia_coli");
    private static final URI BOS = URI.create(NS + "taxon/bos_taurus");
    private static final URI NO_KINGDOM = URI.create(NS + "taxon/no_kingdom");

    private GeneticResourceShaclValidator validator;

    @Override
    protected List<Class<? extends SPARQLResourceModel>> getModelsToClean() {
        // taxa and genetic resources share the germplasm graph
        return List.of(TaxonModel.class, GermplasmModel.class);
    }

    @Before
    public void createTaxa() throws Exception {
        TaxonDAO taxonDAO = new TaxonDAO(getSparqlService());
        taxonDAO.create(taxon(VINIFERA, Oeso.Species.getURI(), "Vitis vinifera", Oeso.Plantae.getURI()));
        taxonDAO.create(taxon(SYLVESTRIS, Oeso.Species.getURI(), "Vitis sylvestris", Oeso.Plantae.getURI()));
        taxonDAO.create(taxon(VITIS, Oeso.Genus.getURI(), "Vitis", Oeso.Plantae.getURI()));
        taxonDAO.create(taxon(COLI, Oeso.Species.getURI(), "Escherichia coli", Oeso.Bacteria.getURI()));
        taxonDAO.create(taxon(BOS, Oeso.Species.getURI(), "Bos taurus", Oeso.Animalia.getURI()));
        taxonDAO.create(taxon(NO_KINGDOM, Oeso.Species.getURI(), "Incertae sedis", null));
        validator = new GeneticResourceShaclValidator(getSparqlService(), "en");
    }

    // ------------------------------------------------------------------ every genetic resource

    @Test
    public void varietyOfAPlantSpeciesIsValid() throws Exception {
        Model data = new LinkedHashModel();
        IRI variety = resource(data, "variety", Oeso.Variety.getURI(), "Syrah", VINIFERA);
        assertValid(data);
        assertTrue(data.contains(variety, RDF.TYPE, null));
    }

    @Test
    public void nameIsMandatory() throws Exception {
        Model data = new LinkedHashModel();
        IRI variety = resource(data, "variety", Oeso.Variety.getURI(), null, VINIFERA);
        assertOnlyViolation(data, variety, "name is mandatory");
    }

    @Test
    public void taxonIsMandatory() throws Exception {
        Model data = new LinkedHashModel();
        IRI strain = resource(data, "strain", Oeso.Strain.getURI(), "K-12", null);
        assertViolation(data, strain, "exactly one taxon");
    }

    @Test
    public void onlyOneTaxonIsAllowed() throws Exception {
        Model data = new LinkedHashModel();
        IRI variety = resource(data, "variety", Oeso.Variety.getURI(), "Syrah", VINIFERA);
        data.add(variety, iri(Oeso.hasTaxon.getURI()), iri(SYLVESTRIS));
        assertViolation(data, variety, "exactly one taxon");
    }

    @Test
    public void aGeneticResourceCannotDeriveFromATaxon() throws Exception {
        Model data = new LinkedHashModel();
        IRI variety = resource(data, "variety", Oeso.Variety.getURI(), "Syrah", VINIFERA);
        data.add(variety, iri(Oeso.fromGeneticResource.getURI()), iri(VINIFERA));
        assertOnlyViolation(data, variety, "only derive from another genetic resource");
    }

    @Test
    public void aStrainCannotDeriveFromAVarietyOrAnAccession() throws Exception {
        URI variety = storeVariety("Syrah", VINIFERA);
        Model data = new LinkedHashModel();
        IRI strain = resource(data, "strain", Oeso.Strain.getURI(), "K-12", COLI);
        data.add(strain, iri(Oeso.fromVariety.getURI()), iri(variety));
        assertOnlyViolation(data, strain, "Only plant material (germplasm) can derive from a variety");

        Model accessionData = new LinkedHashModel();
        IRI isolate = resource(accessionData, "isolate", Oeso.Isolate.getURI(), "Isolate 1", COLI);
        accessionData.add(isolate, iri(Oeso.fromAccession.getURI()), iri(variety));
        assertViolation(accessionData, isolate, "Only plant material (germplasm) can derive from an accession");
    }

    @Test
    public void anyPlantMaterialCanDeriveFromAVariety() throws Exception {
        URI variety = storeVariety("Syrah", VINIFERA);
        Model data = new LinkedHashModel();
        // a germplasm of a type without its own rules, as a custom germplasm type
        IRI clone = resource(data, "clone", Oeso.Germplasm.getURI(), "Syrah clone 1", VINIFERA);
        data.add(clone, iri(Oeso.fromVariety.getURI()), iri(variety));
        assertValid(data);
    }

    @Test
    public void aParentCannotBeATaxon() throws Exception {
        Model data = new LinkedHashModel();
        IRI variety = resource(data, "variety", Oeso.Variety.getURI(), "Syrah", VINIFERA);
        data.add(variety, iri(Oeso.hasParentGeneticResource.getURI()), iri(VINIFERA));
        data.add(variety, iri(Oeso.hasParentGermplasmF.getURI()), iri(SYLVESTRIS));
        assertOnlyViolation(data, variety, "only derive from another genetic resource");
    }

    // ------------------------------------------------------------------ rank and kingdom of the taxon

    @Test
    public void aVarietyCannotBeAttachedToAGenus() throws Exception {
        Model data = new LinkedHashModel();
        IRI variety = resource(data, "variety", Oeso.Variety.getURI(), "Syrah", VITIS);
        assertOnlyViolation(data, variety, "species (not to a genus)");
    }

    @Test
    public void aVarietyMustBeAttachedToAPlant() throws Exception {
        Model data = new LinkedHashModel();
        IRI variety = resource(data, "variety", Oeso.Variety.getURI(), "Syrah", COLI);
        assertOnlyViolation(data, variety, "plant species");
    }

    @Test
    public void aVarietyMustBeAttachedToASpeciesWithAKingdom() throws Exception {
        Model data = new LinkedHashModel();
        IRI variety = resource(data, "variety", Oeso.Variety.getURI(), "Syrah", NO_KINGDOM);
        assertOnlyViolation(data, variety, "plant species");
    }

    @Test
    public void aStrainCannotBeAttachedToAPlant() throws Exception {
        Model data = new LinkedHashModel();
        IRI valid = resource(data, "strain_ok", Oeso.Strain.getURI(), "K-12", COLI);
        IRI invalid = resource(data, "strain_ko", Oeso.Strain.getURI(), "Plant strain", VINIFERA);
        Map<Resource, List<String>> violations = validator.validate(data);
        assertEquals(violations.toString(), Collections.singleton(invalid), violations.keySet());
        assertContains(violations.get(invalid), "cannot be attached to a plant species");
        assertTrue(!violations.containsKey(valid));
    }

    @Test
    public void anIsolateCanBeAttachedToAGenusButNotToAPlant() throws Exception {
        Model data = new LinkedHashModel();
        resource(data, "isolate_ok", Oeso.Isolate.getURI(), "Isolate 1", COLI);
        assertValid(data);

        Model plant = new LinkedHashModel();
        IRI isolate = resource(plant, "isolate_ko", Oeso.Isolate.getURI(), "Isolate 2", VITIS);
        assertOnlyViolation(plant, isolate, "plant taxon");
    }

    @Test
    public void anAnimalBreedMustBeAttachedToAnAnimal() throws Exception {
        Model data = new LinkedHashModel();
        resource(data, "breed_ok", Oeso.AnimalBreed.getURI(), "Holstein", BOS);
        assertValid(data);

        Model plant = new LinkedHashModel();
        IRI breed = resource(plant, "breed_ko", Oeso.AnimalBreed.getURI(), "Plant breed", VINIFERA);
        assertOnlyViolation(plant, breed, "animal species");
    }

    // ------------------------------------------------------------------ same taxon as the source

    @Test
    public void anAccessionHasTheTaxonOfItsVarietyInTheSameBatch() throws Exception {
        Model data = new LinkedHashModel();
        IRI variety = resource(data, "variety", Oeso.Variety.getURI(), "Syrah", VINIFERA);
        IRI accession = resource(data, "accession", Oeso.Accession.getURI(), "Syrah 1", VINIFERA);
        data.add(accession, iri(Oeso.fromVariety.getURI()), variety);
        assertValid(data);

        data.remove(accession, iri(Oeso.hasTaxon.getURI()), null);
        data.add(accession, iri(Oeso.hasTaxon.getURI()), iri(SYLVESTRIS));
        assertOnlyViolation(data, accession, "same taxon as its variety");
    }

    @Test
    public void anAccessionHasTheTaxonOfItsStoredVariety() throws Exception {
        URI storedVariety = storeVariety("stored_variety", VINIFERA);

        Model data = new LinkedHashModel();
        IRI accession = resource(data, "accession", Oeso.Accession.getURI(), "Syrah 1", SYLVESTRIS);
        data.add(accession, iri(Oeso.fromVariety.getURI()), iri(storedVariety));
        assertOnlyViolation(data, accession, "same taxon as its variety");
    }

    @Test
    public void fromVarietyMustPointToAVariety() throws Exception {
        Model data = new LinkedHashModel();
        IRI other = resource(data, "accession_source", Oeso.Accession.getURI(), "Source", VINIFERA);
        IRI accession = resource(data, "accession", Oeso.Accession.getURI(), "Syrah 1", VINIFERA);
        data.add(accession, iri(Oeso.fromVariety.getURI()), other);
        assertViolation(data, accession, "must point to a variety");
    }

    @Test
    public void aLotHasTheTaxonOfItsAccession() throws Exception {
        Model data = new LinkedHashModel();
        IRI accession = resource(data, "accession", Oeso.Accession.getURI(), "Syrah 1", VINIFERA);
        IRI lot = resource(data, "lot", Oeso.SeedLot.getURI(), "Lot 1", SYLVESTRIS);
        data.add(lot, iri(Oeso.fromAccession.getURI()), accession);
        assertOnlyViolation(data, lot, "same taxon as its accession");
    }

    // ------------------------------------------------------------------ genome assemblies

    @Test
    public void aGenomeAssemblyDerivesFromASourceOfTheSameTaxon() throws Exception {
        Model data = new LinkedHashModel();
        IRI strain = resource(data, "strain", Oeso.Strain.getURI(), "K-12", COLI);
        IRI assembly = resource(data, "assembly", Oeso.GenomeAssembly.getURI(), "K-12 assembly", COLI);
        data.add(assembly, iri(Oeso.fromGeneticResource.getURI()), strain);
        data.add(assembly, iri(Oeso.hasNCBIRefSeqAssemblyID.getURI()), VF.createLiteral("GCF_000005845.2"));
        assertValid(data);
    }

    @Test
    public void aGenomeAssemblyNeedsASource() throws Exception {
        Model data = new LinkedHashModel();
        IRI assembly = resource(data, "assembly", Oeso.GenomeAssembly.getURI(), "Orphan assembly", COLI);
        assertOnlyViolation(data, assembly, "must derive from a source resource");
    }

    @Test
    public void aGenomeAssemblyHasTheTaxonOfItsSource() throws Exception {
        Model data = new LinkedHashModel();
        IRI variety = resource(data, "variety", Oeso.Variety.getURI(), "Syrah", VINIFERA);
        IRI assembly = resource(data, "assembly", Oeso.GenomeAssembly.getURI(), "Syrah assembly", SYLVESTRIS);
        data.add(assembly, iri(Oeso.fromGeneticResource.getURI()), variety);
        assertOnlyViolation(data, assembly, "same taxon as its source");
    }

    @Test
    public void aGenomeAssemblyIdentifierHasTheNcbiFormat() throws Exception {
        Model data = new LinkedHashModel();
        IRI strain = resource(data, "strain", Oeso.Strain.getURI(), "K-12", COLI);
        IRI assembly = resource(data, "assembly", Oeso.GenomeAssembly.getURI(), "K-12 assembly", COLI);
        data.add(assembly, iri(Oeso.fromGeneticResource.getURI()), strain);
        data.add(assembly, iri(Oeso.hasNCBIRefSeqAssemblyID.getURI()), VF.createLiteral("ASM584v2"));
        assertOnlyViolation(data, assembly, "GCA_000000000.1");
    }

    // ------------------------------------------------------------------ messages

    @Test
    public void messagesFollowTheUserLanguage() throws Exception {
        Model data = new LinkedHashModel();
        IRI variety = resource(data, "variety", Oeso.Variety.getURI(), "Syrah", VITIS);
        Map<Resource, List<String>> violations = new GeneticResourceShaclValidator(getSparqlService(), "fr").validate(data);
        assertContains(violations.get(variety), "espèce (pas à un genre)");
    }

    // ------------------------------------------------------------------ helpers

    private static TaxonModel taxon(URI uri, String type, String name, String kingdom) {
        TaxonModel taxon = new TaxonModel(uri);
        taxon.setType(URI.create(type));
        taxon.setLabel(new SPARQLLabel(name, ""));
        if (kingdom != null) {
            taxon.setKingdom(URI.create(kingdom));
        }
        return taxon;
    }

    private URI storeVariety(String name, URI species) throws Exception {
        GermplasmModel variety = new GermplasmModel();
        variety.setUri(URI.create(NS + "gr/" + name));
        variety.setType(URI.create(Oeso.Variety.getURI()));
        variety.setLabel(new SPARQLLabel(name, ""));
        variety.setSpecies(new TaxonModel(species));
        getSparqlService().create(variety);
        return variety.getUri();
    }

    /**
     * Adds a genetic resource to the data: type, name (if any) and taxon (if any).
     */
    private static IRI resource(Model data, String localName, String type, String name, URI taxon) {
        IRI resource = VF.createIRI(NS + "gr/" + localName);
        data.add(resource, RDF.TYPE, VF.createIRI(type));
        if (name != null) {
            data.add(resource, RDFS.LABEL, VF.createLiteral(name));
        }
        if (taxon != null) {
            data.add(resource, iri(Oeso.hasTaxon.getURI()), iri(taxon));
        }
        return resource;
    }

    private static IRI iri(String uri) {
        return VF.createIRI(uri);
    }

    private static IRI iri(URI uri) {
        return VF.createIRI(uri.toString());
    }

    private void assertValid(Model data) throws Exception {
        Map<Resource, List<String>> violations = validator.validate(data);
        assertTrue("no violation expected, found: " + violations, violations.isEmpty());
    }

    private void assertViolation(Model data, IRI focus, String expected) throws Exception {
        Map<Resource, List<String>> violations = validator.validate(data);
        assertTrue("a violation was expected on " + focus + ", found: " + violations, violations.containsKey(focus));
        assertContains(violations.get(focus), expected);
    }

    /**
     * Only the focus resource is invalid, and only for one reason.
     */
    private void assertOnlyViolation(Model data, IRI focus, String expected) throws Exception {
        Map<Resource, List<String>> violations = validator.validate(data);
        assertEquals("violations: " + violations, Collections.singleton(focus), violations.keySet());
        assertEquals("violations: " + violations, 1, violations.get(focus).size());
        assertContains(violations.get(focus), expected);
    }

    private static void assertContains(List<String> messages, String expected) {
        assertTrue("expected a message containing '" + expected + "', found: " + messages,
                messages != null && messages.stream().anyMatch(m -> m.contains(expected)));
    }
}
