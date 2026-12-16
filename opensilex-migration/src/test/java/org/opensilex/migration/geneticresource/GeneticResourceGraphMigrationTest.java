//******************************************************************************
//                          GeneticResourceGraphMigrationTest.java
// OpenSILEX - Licence AGPL V3.0 - https://www.gnu.org/licenses/agpl-3.0.en.html
// Copyright © INRAE 2026.
//******************************************************************************
package org.opensilex.migration.geneticresource;

import org.apache.jena.arq.querybuilder.AskBuilder;
import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.opensilex.core.AbstractMongoIntegrationTest;
import org.opensilex.core.geneticresource.dal.GeneticResourceModel;
import org.opensilex.core.ontology.Oeso;
import org.opensilex.core.taxon.dal.TaxonModel;
import org.opensilex.sparql.service.SPARQLService;

import java.net.URI;
import java.nio.file.Path;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Split of the former "germplasm" graph: taxa to the taxon graph, the rest to the genetic resource graph.
 */
public class GeneticResourceGraphMigrationTest extends AbstractMongoIntegrationTest {

    private static final String NS = "http://test.opensilex.org/graph-migration/";
    private static final String VINIFERA = NS + "vitis_vinifera";
    private static final String VITIS = NS + "vitis";
    private static final String SYRAH = NS + "syrah";
    private static final String CREATED_BEFORE = NS + "created_before_the_migration";

    @Rule
    public TemporaryFolder tmpFolder = new TemporaryFolder();

    private SPARQLService sparql;
    private Path reportPath;
    private String formerGraph;
    private String resourceGraph;
    private String taxonGraph;

    @Before
    public void insertLegacyData() throws Exception {
        sparql = getSparqlService();
        reportPath = tmpFolder.getRoot().toPath().resolve("report.csv");
        URI resourceGraphUri = sparql.getDefaultGraphURI(GeneticResourceModel.class);
        resourceGraph = resourceGraphUri.toString();
        taxonGraph = sparql.getDefaultGraphURI(TaxonModel.class).toString();
        formerGraph = resourceGraphUri.resolve(GeneticResourceGraphMigration.FORMER_GRAPH).toString();

        sparql.executeUpdateQuery("INSERT DATA { GRAPH <" + formerGraph + "> { "
                + "<" + VINIFERA + "> a <" + Oeso.Species.getURI() + "> ; <" + Oeso.hasGenus.getURI() + "> <" + VITIS + "> . "
                + "<" + VITIS + "> a <" + Oeso.Genus.getURI() + "> . "
                + "<" + SYRAH + "> a <" + Oeso.Variety.getURI() + "> ; <" + Oeso.hasTaxon.getURI() + "> <" + VINIFERA + "> . "
                + "} }");
        // created in the new graph between the deployment and the migration: must be kept
        sparql.executeUpdateQuery("INSERT DATA { GRAPH <" + resourceGraph + "> { "
                + "<" + CREATED_BEFORE + "> a <" + Oeso.Strain.getURI() + "> . } }");
    }

    @After
    public void clearData() throws Exception {
        sparql.clearGraph(URI.create(formerGraph));
        for (String uri : List.of(VINIFERA, VITIS, SYRAH, CREATED_BEFORE)) {
            sparql.executeUpdateQuery("DELETE WHERE { GRAPH ?g { <" + uri + "> ?p ?o } }");
        }
    }

    @Test
    public void splitsTheFormerGraph() throws Exception {
        List<GeneticResourceGraphMigration.ReportLine> report = migration(false).run();

        assertTrue(has(taxonGraph, VINIFERA, Oeso.Species.getURI()));
        assertTrue("all the triples of a taxon move", sparql.executeAskQuery(new AskBuilder().addGraph(
                "<" + taxonGraph + ">", "<" + VINIFERA + ">", "<" + Oeso.hasGenus.getURI() + ">", "<" + VITIS + ">")));
        assertTrue(has(taxonGraph, VITIS, Oeso.Genus.getURI()));
        assertTrue(has(resourceGraph, SYRAH, Oeso.Variety.getURI()));
        assertFalse(has(taxonGraph, SYRAH, Oeso.Variety.getURI()));
        assertFalse(has(resourceGraph, VINIFERA, Oeso.Species.getURI()));
        assertTrue("kept", has(resourceGraph, CREATED_BEFORE, Oeso.Strain.getURI()));
        assertFalse("former graph dropped", sparql.executeAskQuery(new AskBuilder()
                .addGraph("<" + formerGraph + ">", "?s", "?p", "?o")));

        assertEquals(3, report.size());
        assertTrue(report.contains(new GeneticResourceGraphMigration.ReportLine(VINIFERA, formerGraph, taxonGraph)));
        assertTrue(report.contains(new GeneticResourceGraphMigration.ReportLine(SYRAH, formerGraph, resourceGraph)));
    }

    @Test
    public void dryRunWritesTheSameReportAndNothingElse() throws Exception {
        List<GeneticResourceGraphMigration.ReportLine> dryRunReport = migration(true).run();

        assertTrue(has(formerGraph, VINIFERA, Oeso.Species.getURI()));
        assertFalse(has(taxonGraph, VINIFERA, Oeso.Species.getURI()));

        assertEquals(dryRunReport, migration(false).run());
    }

    @Test
    public void aSecondRunChangesNothing() throws Exception {
        migration(false).run();

        assertTrue(migration(false).run().isEmpty());
        assertTrue(has(taxonGraph, VINIFERA, Oeso.Species.getURI()));
        assertTrue(has(resourceGraph, SYRAH, Oeso.Variety.getURI()));
    }

    private GeneticResourceGraphMigration migration(boolean dryRun) {
        GeneticResourceGraphMigration migration = new GeneticResourceGraphMigration();
        migration.setSparql(sparql);
        migration.setDryRun(dryRun);
        migration.setReportPath(reportPath);
        return migration;
    }

    private boolean has(String graph, String subject, String type) throws Exception {
        return sparql.executeAskQuery(new AskBuilder().addGraph("<" + graph + ">",
                "<" + subject + ">", "a", "<" + type + ">"));
    }
}
