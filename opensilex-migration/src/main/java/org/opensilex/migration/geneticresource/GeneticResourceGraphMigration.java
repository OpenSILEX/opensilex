//******************************************************************************
//                          GeneticResourceGraphMigration.java
// OpenSILEX - Licence AGPL V3.0 - https://www.gnu.org/licenses/agpl-3.0.en.html
// Copyright © INRAE 2026.
//******************************************************************************
package org.opensilex.migration.geneticresource;

import org.apache.jena.arq.querybuilder.SelectBuilder;
import org.apache.jena.arq.querybuilder.WhereBuilder;
import org.apache.jena.graph.Node;
import org.apache.jena.graph.NodeFactory;
import org.apache.jena.sparql.core.Var;
import org.apache.jena.vocabulary.RDF;
import org.apache.jena.vocabulary.RDFS;
import org.opensilex.OpenSilex;
import org.opensilex.core.geneticresource.dal.GeneticResourceModel;
import org.opensilex.core.ontology.Oeso;
import org.opensilex.core.taxon.dal.TaxonModel;
import org.opensilex.sparql.service.SPARQLService;
import org.opensilex.sparql.service.SPARQLServiceFactory;
import org.opensilex.sparql.utils.Ontology;
import org.opensilex.update.OpenSilexModuleUpdate;
import org.opensilex.update.OpensilexModuleUpdateException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import static org.opensilex.sparql.service.SPARQLQueryHelper.makeVar;

/**
 * Genetic resources generalization: splits the former "germplasm" graph in two. 
 * <ul>
 *     <li>the taxa (resources typed with a sub-class of oeso:Taxon) go to the taxon graph ({@link TaxonModel#GRAPH});</li>
 *     <li>everything else (germplasm and other genetic resources) goes to the genetic resource graph
 *     ({@link GeneticResourceModel#GRAPH});</li>
 *     <li>the former graph is then dropped.</li>
 * </ul>
 *
 * <p>The triples are added to the new graphs, which are not emptied first: a resource created before the
 * migration is kept. Everything is written in one transaction. Idempotent: once the former graph is dropped,
 * a second run changes nothing.</p>
 *
 * <p>Run: {@code opensilex system run-update org.opensilex.migration.geneticresource.GeneticResourceGraphMigration}
 * with optional system properties:</p>
 * <ul>
 *     <li>{@code -Dtaxon.migration.dryRun=true}: report only (the same report), no write;</li>
 *     <li>{@code -Dtaxon.migration.report=/path/report.csv}: report location (default: temporary directory).</li>
 * </ul>
 */
public class GeneticResourceGraphMigration implements OpenSilexModuleUpdate {

    private static final Logger LOGGER = LoggerFactory.getLogger(GeneticResourceGraphMigration.class);

    /** Name of the former graph, next to the new ones ({base}/set/germplasm). */
    static final String FORMER_GRAPH = "germplasm";

    private OpenSilex opensilex;
    private SPARQLService sparql;
    private boolean dryRun = Boolean.parseBoolean(System.getProperty("taxon.migration.dryRun", "false"));
    private Path reportPath = Path.of(System.getProperty("taxon.migration.report",
            Path.of(System.getProperty("java.io.tmpdir"), "genetic-resource-graph-report.csv").toString()));

    @Override
    public OffsetDateTime getDate() {
        return OffsetDateTime.parse("2026-10-14T00:00:00Z");
    }

    @Override
    public String getDescription() {
        return "Genetic resources step 0: the germplasm graph is split into the genetic-resource and taxon graphs";
    }

    @Override
    public void setOpensilex(OpenSilex opensilex) {
        this.opensilex = opensilex;
    }

    /** For tests. */
    void setSparql(SPARQLService sparql) {
        this.sparql = sparql;
    }

    /** For tests. */
    void setDryRun(boolean dryRun) {
        this.dryRun = dryRun;
    }

    /** For tests. */
    void setReportPath(Path reportPath) {
        this.reportPath = reportPath;
    }

    @Override
    public void execute() throws OpensilexModuleUpdateException {
        try {
            if (sparql == null) {
                sparql = opensilex.getServiceInstance(SPARQLService.DEFAULT_SPARQL_SERVICE, SPARQLServiceFactory.class)
                        .provide();
            }
            run();
        } catch (Exception e) {
            throw new OpensilexModuleUpdateException(this, e);
        }
    }

    /** Package visible for tests. @return the report lines (the CSV without its header) */
    List<ReportLine> run() throws Exception {
        URI resourceGraph = sparql.getDefaultGraphURI(GeneticResourceModel.class);
        URI taxonGraph = sparql.getDefaultGraphURI(TaxonModel.class);
        URI formerGraph = resourceGraph.resolve(FORMER_GRAPH);

        List<ReportLine> report = readSubjects(formerGraph, resourceGraph, taxonGraph);
        if (!dryRun && !report.isEmpty()) {
            write(formerGraph, resourceGraph, taxonGraph);
        }
        writeReport(report);
        LOGGER.info("Genetic resource graph migration done (dryRun={}): {} resource(s) moved from {}. Report: {}",
                dryRun, report.size(), formerGraph, reportPath);
        return report;
    }

    /** One line per subject of the former graph, with the graph it goes to. */
    private List<ReportLine> readSubjects(URI formerGraph, URI resourceGraph, URI taxonGraph) throws Exception {
        Node graph = NodeFactory.createURI(formerGraph.toString());
        Var subject = makeVar("s");
        Var type = makeVar("type");

        Set<String> taxa = new HashSet<>();
        SelectBuilder taxonSelect = new SelectBuilder().setDistinct(true).addVar(subject);
        taxonSelect.addGraph(graph, new WhereBuilder().addWhere(subject, RDF.type, type));
        taxonSelect.addWhere(type, Ontology.subClassAny, Oeso.Taxon);
        sparql.executeSelectQuery(taxonSelect, result -> taxa.add(result.getStringValue("s")));

        Set<String> subjects = new TreeSet<>();
        SelectBuilder allSelect = new SelectBuilder().setDistinct(true).addVar(subject);
        allSelect.addGraph(graph, new WhereBuilder().addWhere(subject, makeVar("p"), makeVar("o")));
        sparql.executeSelectQuery(allSelect, result -> subjects.add(result.getStringValue("s")));

        List<ReportLine> lines = new ArrayList<>();
        for (String uri : subjects) {
            URI target = taxa.contains(uri) ? taxonGraph : resourceGraph;
            lines.add(new ReportLine(uri, formerGraph.toString(), target.toString()));
        }
        return lines;
    }

    private void write(URI formerGraph, URI resourceGraph, URI taxonGraph) throws Exception {
        try {
            sparql.startTransaction();
            sparql.executeUpdateQuery("INSERT { GRAPH <" + taxonGraph + "> { ?s ?p ?o } } "
                    + "WHERE { GRAPH <" + formerGraph + "> { ?s ?p ?o } " + isTaxon(formerGraph) + " }");
            sparql.executeUpdateQuery("INSERT { GRAPH <" + resourceGraph + "> { ?s ?p ?o } } "
                    + "WHERE { GRAPH <" + formerGraph + "> { ?s ?p ?o } "
                    + "FILTER NOT EXISTS { " + isTaxon(formerGraph) + " } }");
            sparql.executeUpdateQuery("DROP SILENT GRAPH <" + formerGraph + ">");
            sparql.commitTransaction();
        } catch (Exception e) {
            sparql.rollbackTransaction(e);
            throw e;
        }
    }

    /** ?s is typed, in the former graph, with a sub-class of oeso:Taxon (the hierarchy is read from the ontologies). */
    private static String isTaxon(URI formerGraph) {
        return "GRAPH <" + formerGraph + "> { ?s a ?taxonType } "
                + "?taxonType <" + RDFS.subClassOf.getURI() + ">* <" + Oeso.Taxon.getURI() + "> .";
    }

    private void writeReport(List<ReportLine> report) throws IOException {
        List<String> lines = new ArrayList<>();
        lines.add("uri;from;to");
        for (ReportLine line : report) {
            lines.add(String.join(";", line.uri(), line.from(), line.to()));
        }
        Files.write(reportPath, lines, StandardCharsets.UTF_8);
    }

    /** One resource of the former graph and the graph it goes to. */
    record ReportLine(String uri, String from, String to) {
    }
}
