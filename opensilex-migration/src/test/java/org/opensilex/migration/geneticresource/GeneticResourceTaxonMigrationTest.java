//******************************************************************************
//                          GeneticResourceTaxonMigrationTest.java
// OpenSILEX - Licence AGPL V3.0 - https://www.gnu.org/licenses/agpl-3.0.en.html
// Copyright © INRAE 2026.
//******************************************************************************
package org.opensilex.migration.geneticresource;

import org.apache.jena.arq.querybuilder.AskBuilder;
import org.apache.jena.rdf.model.Property;
import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.opensilex.core.AbstractMongoIntegrationTest;
import org.opensilex.core.ontology.Oeso;
import org.opensilex.sparql.service.SPARQLService;

import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Migration of the legacy germplasm data to the genetic resources model: renamed properties, taxon of the
 * resources (fromSpecies or copied from the accession / variety), taxon and genetic resources of the scientific
 * objects, report.
 */
public class GeneticResourceTaxonMigrationTest extends AbstractMongoIntegrationTest {

    private static final String NS = "http://test.opensilex.org/migration/";
    private static final String GERMPLASM_GRAPH = NS + "set/germplasm";
    private static final String EXPERIMENT_GRAPH = NS + "experiment/xp1";

    private static final String VINIFERA = NS + "vitis_vinifera";
    private static final String COLI = NS + "escherichia_coli";
    private static final String SYRAH = NS + "syrah";
    private static final String PARENT = NS + "parent";
    private static final String ACCESSION = NS + "syrah_accession";
    private static final String LOT = NS + "syrah_lot";
    private static final String ORPHAN_LOT = NS + "orphan_lot";
    private static final String WRONG_VARIETY = NS + "wrong_variety";
    private static final String PLOT = NS + "plot1";
    private static final String BAD_PLOT = NS + "plot2";
    private static final String UNKNOWN = NS + "deleted_resource";

    @Rule
    public TemporaryFolder tmpFolder = new TemporaryFolder();

    private SPARQLService sparql;
    private Path reportPath;

    @Before
    public void insertLegacyData() throws Exception {
        sparql = getSparqlService();
        reportPath = tmpFolder.getRoot().toPath().resolve("report.csv");
        sparql.executeUpdateQuery("INSERT DATA { GRAPH <" + GERMPLASM_GRAPH + "> { "
                + species(VINIFERA, Oeso.Plantae.getURI())
                + species(COLI, Oeso.Bacteria.getURI())
                // a variety of the old model: fromSpecies, hasId, a parent
                + resource(SYRAH, Oeso.Variety) + link(SYRAH, Oeso.fromSpecies, VINIFERA)
                + "<" + SYRAH + "> <" + Oeso.hasId.getURI() + "> \"SYR-01\" . "
                + link(SYRAH, Oeso.hasParentGermplasm, PARENT)
                + resource(PARENT, Oeso.Variety) + link(PARENT, Oeso.fromSpecies, VINIFERA)
                // no species: the taxon comes from the variety, then from the accession
                + resource(ACCESSION, Oeso.Accession) + link(ACCESSION, Oeso.fromVariety, SYRAH)
                + resource(LOT, Oeso.PlantMaterialLot) + link(LOT, Oeso.fromAccession, ACCESSION)
                + resource(ORPHAN_LOT, Oeso.PlantMaterialLot)
                // plant material attached to a bacterium
                + resource(WRONG_VARIETY, Oeso.Variety) + link(WRONG_VARIETY, Oeso.fromSpecies, COLI)
                + "} }");
        sparql.executeUpdateQuery("INSERT DATA { GRAPH <" + EXPERIMENT_GRAPH + "> { "
                + resource(PLOT, Oeso.ScientificObject)
                + link(PLOT, Oeso.hasGermplasm, VINIFERA) + link(PLOT, Oeso.hasGermplasm, SYRAH)
                // a link towards a resource that no longer exists
                + link(PLOT, Oeso.hasGermplasm, UNKNOWN)
                // the species is not the taxon of the variety
                + resource(BAD_PLOT, Oeso.ScientificObject)
                + link(BAD_PLOT, Oeso.hasGermplasm, COLI) + link(BAD_PLOT, Oeso.hasGermplasm, SYRAH)
                + "} }");
    }

    @After
    public void clearGraphs() throws Exception {
        sparql.clearGraph(URI.create(GERMPLASM_GRAPH));
        sparql.clearGraph(URI.create(EXPERIMENT_GRAPH));
    }

    @Test
    public void migratesTheLegacyData() throws Exception {
        migration(false).run();

        assertTrue(has(GERMPLASM_GRAPH, SYRAH, Oeso.hasTaxon, VINIFERA));
        assertFalse(has(GERMPLASM_GRAPH, SYRAH, Oeso.fromSpecies, VINIFERA));
        assertTrue(sparql.executeAskQuery(new AskBuilder().addGraph(node(GERMPLASM_GRAPH),
                "<" + SYRAH + ">", "<" + Oeso.hasCode.getURI() + ">", "\"SYR-01\"")));
        assertTrue(has(GERMPLASM_GRAPH, SYRAH, Oeso.hasParentGeneticResource, PARENT));
        assertFalse(has(GERMPLASM_GRAPH, SYRAH, Oeso.hasParentGermplasm, PARENT));

        assertTrue("copied from the variety", has(GERMPLASM_GRAPH, ACCESSION, Oeso.hasTaxon, VINIFERA));
        assertTrue("copied through the accession", has(GERMPLASM_GRAPH, LOT, Oeso.hasTaxon, VINIFERA));

        assertTrue(has(EXPERIMENT_GRAPH, PLOT, Oeso.hasTaxon, VINIFERA));
        assertFalse(has(EXPERIMENT_GRAPH, PLOT, Oeso.hasGermplasm, VINIFERA));
        assertTrue("the variety is renamed", has(EXPERIMENT_GRAPH, PLOT, Oeso.hasGeneticResource, SYRAH));
        assertFalse(has(EXPERIMENT_GRAPH, PLOT, Oeso.hasGermplasm, SYRAH));
        assertTrue("an unknown URI is renamed too", has(EXPERIMENT_GRAPH, PLOT, Oeso.hasGeneticResource, UNKNOWN));
        assertFalse(has(EXPERIMENT_GRAPH, PLOT, Oeso.hasGermplasm, UNKNOWN));
        assertTrue("species link left unchanged", has(EXPERIMENT_GRAPH, BAD_PLOT, Oeso.hasGermplasm, COLI));
        assertFalse(has(EXPERIMENT_GRAPH, BAD_PLOT, Oeso.hasTaxon, COLI));
        assertTrue("its variety is renamed", has(EXPERIMENT_GRAPH, BAD_PLOT, Oeso.hasGeneticResource, SYRAH));

        String csv = Files.readString(reportPath);
        assertTrue(csv.contains(ORPHAN_LOT + ";" + GERMPLASM_GRAPH + ";" + Oeso.PlantMaterialLot.getURI()
                + ";" + GeneticResourceTaxonMigration.PROBLEM + ";\"no taxon\""));
        assertTrue(csv.contains(WRONG_VARIETY) && csv.contains("plant material attached to a taxon of kingdom"));
        assertTrue(csv.contains(BAD_PLOT) && csv.contains("species link left unchanged"));
        assertTrue(csv.contains("hasGermplasm " + SYRAH + " -> hasGeneticResource"));
    }

    @Test
    public void dryRunWritesTheSameReportAndNothingElse() throws Exception {
        List<GeneticResourceTaxonMigration.ReportLine> dryRunReport = migration(true).run();

        assertTrue(has(GERMPLASM_GRAPH, SYRAH, Oeso.fromSpecies, VINIFERA));
        assertFalse(has(GERMPLASM_GRAPH, SYRAH, Oeso.hasTaxon, VINIFERA));
        assertFalse(has(EXPERIMENT_GRAPH, PLOT, Oeso.hasTaxon, VINIFERA));

        assertEquals(dryRunReport, migration(false).run());
    }

    @Test
    public void aSecondRunChangesNothing() throws Exception {
        migration(false).run();
        List<GeneticResourceTaxonMigration.ReportLine> second = migration(false).run();

        assertTrue("only the cases to correct by hand remain", second.stream()
                .allMatch(line -> GeneticResourceTaxonMigration.PROBLEM.equals(line.action())));
        assertTrue(has(GERMPLASM_GRAPH, LOT, Oeso.hasTaxon, VINIFERA));
        assertTrue("the conflict is still seen once the variety is renamed",
                has(EXPERIMENT_GRAPH, BAD_PLOT, Oeso.hasGermplasm, COLI));
        assertFalse(has(EXPERIMENT_GRAPH, BAD_PLOT, Oeso.hasTaxon, COLI));
    }

    private GeneticResourceTaxonMigration migration(boolean dryRun) {
        GeneticResourceTaxonMigration migration = new GeneticResourceTaxonMigration();
        migration.setSparql(sparql);
        migration.setDryRun(dryRun);
        migration.setReportPath(reportPath);
        return migration;
    }

    private boolean has(String graph, String subject, Property property, String object) throws Exception {
        return sparql.executeAskQuery(new AskBuilder().addGraph(node(graph),
                "<" + subject + ">", "<" + property.getURI() + ">", "<" + object + ">"));
    }

    private static String node(String uri) {
        return "<" + uri + ">";
    }

    private static String species(String uri, String kingdom) {
        return "<" + uri + "> a <" + Oeso.Species.getURI() + "> . "
                + "<" + uri + "> <" + Oeso.belongsTo.getURI() + "> <" + kingdom + "> . ";
    }

    private static String resource(String uri, org.apache.jena.rdf.model.Resource type) {
        return "<" + uri + "> a <" + type.getURI() + "> . ";
    }

    private static String link(String subject, Property property, String object) {
        return "<" + subject + "> <" + property.getURI() + "> <" + object + "> . ";
    }
}
