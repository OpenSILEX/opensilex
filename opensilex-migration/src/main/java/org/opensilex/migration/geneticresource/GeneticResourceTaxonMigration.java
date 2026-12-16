//******************************************************************************
//                          GeneticResourceTaxonMigration.java
// OpenSILEX - Licence AGPL V3.0 - https://www.gnu.org/licenses/agpl-3.0.en.html
// Copyright © INRAE 2026.
//******************************************************************************
package org.opensilex.migration.geneticresource;

import org.apache.jena.arq.querybuilder.SelectBuilder;
import org.apache.jena.arq.querybuilder.WhereBuilder;
import org.apache.jena.rdf.model.Property;
import org.apache.jena.rdf.model.Resource;
import org.apache.jena.sparql.core.Var;
import org.apache.jena.vocabulary.RDF;
import org.apache.jena.vocabulary.RDFS;
import org.opensilex.OpenSilex;
import org.opensilex.core.ontology.Oeso;
import org.opensilex.sparql.service.SPARQLService;
import org.opensilex.sparql.service.SPARQLServiceFactory;
import org.opensilex.sparql.utils.Ontology;
import org.opensilex.update.OpenSilexModuleUpdate;
import org.opensilex.update.OpensilexModuleUpdateException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;

import static org.opensilex.sparql.service.SPARQLQueryHelper.makeVar;

/**
 * Step 2 of the genetic resources generalization. Run it AFTER {@link SpeciesToTaxonMigration} and after the
 * ontologies are reloaded (the new terms and sub-classes are needed). In the graph of each piece of data:
 * <ol>
 *     <li>genetic resources: {@code fromSpecies} becomes {@code hasTaxon}, {@code hasId} becomes {@code hasCode},
 *     {@code hasParentGermplasm} becomes {@code hasParentGeneticResource};</li>
 *     <li>a genetic resource still without taxon receives the taxon of its accession or variety (lot, accession,
 *     variety chains). The taxon is written in the data: nothing is deduced afterwards;</li>
 *     <li>scientific objects: {@code hasGermplasm} towards a species becomes {@code hasTaxon}. An object that cites
 *     several species, or a species that is not the taxon of its other genetic resources, keeps its species link;</li>
 *     <li>scientific objects: every other {@code hasGermplasm} link becomes {@code hasGeneticResource};</li>
 *     <li>a CSV report lists every change and every case to correct by hand (no taxon, conflicts, plant material
 *     attached to a non plant taxon). These resources would be refused by the SHACL rules on their next update.</li>
 * </ol>
 *
 * <p>Idempotent: a second run changes nothing. Everything is written in one transaction.</p>
 *
 * <p>Run: {@code opensilex system run-update org.opensilex.migration.geneticresource.GeneticResourceTaxonMigration}
 * with optional system properties:</p>
 * <ul>
 *     <li>{@code -Dtaxon.migration.dryRun=true}: report only (the same report), no write;</li>
 *     <li>{@code -Dtaxon.migration.report=/path/report.csv}: report location (default: temporary directory).</li>
 * </ul>
 */
public class GeneticResourceTaxonMigration implements OpenSilexModuleUpdate {

    private static final Logger LOGGER = LoggerFactory.getLogger(GeneticResourceTaxonMigration.class);

    /** Depth of the lot -> accession -> variety chains. */
    private static final int MAX_INHERITANCE_DEPTH = 3;
    /** Triples per INSERT DATA / DELETE DATA request. */
    private static final int BATCH_SIZE = 2000;

    static final String RENAMED = "renamed";
    static final String TAXON_FROM_SPECIES = "taxon from fromSpecies";
    static final String TAXON_COPIED = "taxon copied";
    static final String OBJECT_TAXON = "scientific object taxon";
    static final String PROBLEM = "TO CORRECT";

    private OpenSilex opensilex;
    private SPARQLService sparql;
    private boolean dryRun = Boolean.parseBoolean(System.getProperty("taxon.migration.dryRun", "false"));
    private Path reportPath = Path.of(System.getProperty("taxon.migration.report",
            Path.of(System.getProperty("java.io.tmpdir"), "genetic-resource-taxon-report.csv").toString()));

    private final List<ReportLine> report = new ArrayList<>();
    private final Map<String, List<String>> deletes = new LinkedHashMap<>();
    private final Map<String, List<String>> inserts = new LinkedHashMap<>();

    @Override
    public OffsetDateTime getDate() {
        return OffsetDateTime.parse("2026-10-16T00:00:00Z");
    }

    @Override
    public String getDescription() {
        return "Genetic resources step 2: fromSpecies, hasId, hasParentGermplasm and hasGermplasm renamed, "
                + "taxon of the resources and scientific objects";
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
        report.clear();
        deletes.clear();
        inserts.clear();

        int renamed = reportRename(Oeso.hasId, Oeso.hasCode)
                + reportRename(Oeso.hasParentGermplasm, Oeso.hasParentGeneticResource);
        Map<String, GeneticResourceRow> resources = readGeneticResources();
        Map<String, String> taxa = migrateResourceTaxa(resources);
        migrateScientificObjects(taxa);
        reportPlantMaterialWithNonPlantTaxon(resources, taxa);

        if (!dryRun) {
            write(renamed > 0);
        }
        writeReport();
        LOGGER.info("Genetic resource taxon migration done (dryRun={}): {} line(s). Report: {}",
                dryRun, report.size(), reportPath);
        return report;
    }

    // ------------------------------------------------------------------ 1. renamed properties

    /** Reports the genetic resources that use the old property. @return their number */
    private int reportRename(Property oldProperty, Property newProperty) throws Exception {
        Var graph = makeVar("g");
        Var resource = makeVar("r");
        Var type = makeVar("type");
        SelectBuilder select = new SelectBuilder().setDistinct(true).addVar(graph).addVar(resource).addVar(type);
        select.addGraph(graph, new WhereBuilder()
                .addWhere(resource, oldProperty, makeVar("o"))
                .addWhere(resource, RDF.type, type));
        select.addWhere(type, Ontology.subClassAny, Oeso.GeneticResource);
        List<ReportLine> lines = new ArrayList<>();
        sparql.executeSelectQuery(select, result -> lines.add(new ReportLine(result.getStringValue("r"),
                result.getStringValue("g"), result.getStringValue("type"), RENAMED,
                shortName(oldProperty) + " -> " + shortName(newProperty))));
        report.addAll(lines);
        return lines.size();
    }

    /** One update per renamed property: the values (literals included) are moved as they are. */
    private static String renameUpdate(Property oldProperty, Property newProperty) {
        return "DELETE { GRAPH ?g { ?r <" + oldProperty.getURI() + "> ?o } } "
                + "INSERT { GRAPH ?g { ?r <" + newProperty.getURI() + "> ?o } } "
                + "WHERE { GRAPH ?g { ?r <" + oldProperty.getURI() + "> ?o . ?r a ?type } "
                + "?type <" + RDFS.subClassOf.getURI() + ">* <" + Oeso.GeneticResource.getURI() + "> }";
    }

    // ------------------------------------------------------------------ 2. taxon of the genetic resources

    private Map<String, GeneticResourceRow> readGeneticResources() throws Exception {
        Var graph = makeVar("g");
        Var resource = makeVar("r");
        Var type = makeVar("type");
        SelectBuilder select = new SelectBuilder().setDistinct(true)
                .addVar(graph).addVar(resource).addVar(type)
                .addVar("taxon").addVar("species").addVar("variety").addVar("accession");
        select.addGraph(graph, new WhereBuilder()
                .addWhere(resource, RDF.type, type)
                .addOptional(resource, Oeso.hasTaxon, makeVar("taxon"))
                .addOptional(resource, Oeso.fromSpecies, makeVar("species"))
                .addOptional(resource, Oeso.fromVariety, makeVar("variety"))
                .addOptional(resource, Oeso.fromAccession, makeVar("accession")));
        select.addWhere(type, Ontology.subClassAny, Oeso.GeneticResource);

        Map<String, GeneticResourceRow> rows = new LinkedHashMap<>();
        sparql.executeSelectQuery(select, result -> {
            GeneticResourceRow row = rows.computeIfAbsent(result.getStringValue("r"),
                    uri -> new GeneticResourceRow(uri, result.getStringValue("g"), result.getStringValue("type")));
            addIfPresent(row.taxa, result.getStringValue("taxon"));
            addIfPresent(row.species, result.getStringValue("species"));
            addIfPresent(row.sources, result.getStringValue("accession"));
            addIfPresent(row.sources, result.getStringValue("variety"));
        });
        return rows;
    }

    /** @return the taxon of each genetic resource, once migrated */
    private Map<String, String> migrateResourceTaxa(Map<String, GeneticResourceRow> resources) {
        Map<String, String> taxa = new HashMap<>();

        // fromSpecies -> hasTaxon
        for (GeneticResourceRow row : resources.values()) {
            Set<String> candidates = new TreeSet<>(row.taxa);
            candidates.addAll(row.species);
            if (candidates.size() > 1) {
                problem(row, "several taxa " + candidates + ": choose one (fromSpecies is kept)");
                continue;
            }
            if (candidates.isEmpty()) {
                continue;
            }
            String taxon = candidates.iterator().next();
            taxa.put(row.uri, taxon);
            for (String species : row.species) {
                delete(row.graph, row.uri, Oeso.fromSpecies, species);
            }
            if (row.taxa.isEmpty()) {
                insert(row.graph, row.uri, Oeso.hasTaxon, taxon);
                report.add(new ReportLine(row.uri, row.graph, row.type, TAXON_FROM_SPECIES, taxon));
            }
        }

        // the taxon of the accession or the variety, for the resources still without taxon
        for (int depth = 0; depth < MAX_INHERITANCE_DEPTH; depth++) {
            Map<String, String> copied = new HashMap<>();
            for (GeneticResourceRow row : resources.values()) {
                if (taxa.containsKey(row.uri) || row.inConflict) {
                    continue;
                }
                Set<String> sourceTaxa = new TreeSet<>();
                row.sources.stream().filter(taxa::containsKey).forEach(source -> sourceTaxa.add(taxa.get(source)));
                if (sourceTaxa.size() == 1) {
                    copied.put(row.uri, sourceTaxa.iterator().next());
                } else if (sourceTaxa.size() > 1) {
                    problem(row, "its accession and variety have different taxa " + sourceTaxa);
                }
            }
            copied.forEach((uri, taxon) -> {
                GeneticResourceRow row = resources.get(uri);
                taxa.put(uri, taxon);
                insert(row.graph, uri, Oeso.hasTaxon, taxon);
                report.add(new ReportLine(uri, row.graph, row.type, TAXON_COPIED,
                        taxon + " (from " + String.join(" ", row.sources) + ")"));
            });
        }

        resources.values().stream()
                .filter(row -> !taxa.containsKey(row.uri) && !row.inConflict)
                .forEach(row -> problem(row, "no taxon"));
        return taxa;
    }

    // ------------------------------------------------------------------ 3. scientific objects

    private void migrateScientificObjects(Map<String, String> resourceTaxa) throws Exception {
        Var graph = makeVar("g");
        Var object = makeVar("so");
        Var linked = makeVar("linked");
        Var linkedType = makeVar("linkedType");
        SelectBuilder select = new SelectBuilder().setDistinct(true)
                .addVar(graph).addVar(object).addVar(linked).addVar(linkedType).addVar("objectTaxon")
                .addVar("migrated");
        select.addGraph(graph, new WhereBuilder()
                .addWhere(object, Oeso.hasGermplasm, linked)
                .addOptional(object, Oeso.hasTaxon, makeVar("objectTaxon"))
                // links already migrated by a previous run: still compared with the species
                .addOptional(object, Oeso.hasGeneticResource, makeVar("migrated")));
        // optional: a link towards an unknown URI is renamed too
        select.addOptional(new WhereBuilder().addGraph(makeVar("g2"), linked, RDF.type, linkedType));

        Set<String> speciesTypes = subClassesOf(Oeso.Species);
        Map<String, ScientificObjectRow> objects = new LinkedHashMap<>();
        sparql.executeSelectQuery(select, result -> {
            String graphUri = result.getStringValue("g");
            ScientificObjectRow row = objects.computeIfAbsent(graphUri + " " + result.getStringValue("so"),
                    key -> new ScientificObjectRow(result.getStringValue("so"), graphUri));
            addIfPresent(row.taxa, result.getStringValue("objectTaxon"));
            addIfPresent(row.migratedResources, result.getStringValue("migrated"));
            String linkedUri = result.getStringValue("linked");
            if (speciesTypes.contains(result.getStringValue("linkedType"))) {
                row.species.add(linkedUri);
            } else {
                row.resources.add(linkedUri);
            }
        });

        for (ScientificObjectRow row : objects.values()) {
            for (String resource : row.resources) {
                delete(row.graph, row.uri, Oeso.hasGermplasm, resource);
                insert(row.graph, row.uri, Oeso.hasGeneticResource, resource);
                report.add(new ReportLine(row.uri, row.graph, Oeso.ScientificObject.getURI(), RENAMED,
                        "hasGermplasm " + resource + " -> hasGeneticResource"));
            }
            if (row.species.isEmpty()) {
                continue;
            }
            Set<String> expected = new TreeSet<>(row.species);
            expected.addAll(row.taxa);
            Stream.concat(row.resources.stream(), row.migratedResources.stream())
                    .filter(resourceTaxa::containsKey)
                    .forEach(r -> expected.add(resourceTaxa.get(r)));
            if (expected.size() > 1) {
                report.add(new ReportLine(row.uri, row.graph, Oeso.ScientificObject.getURI(), PROBLEM,
                        "species, taxon and genetic resources disagree " + expected + ": species link left unchanged"));
                continue;
            }
            String species = row.species.iterator().next();
            delete(row.graph, row.uri, Oeso.hasGermplasm, species);
            if (row.taxa.isEmpty()) {
                insert(row.graph, row.uri, Oeso.hasTaxon, species);
            }
            report.add(new ReportLine(row.uri, row.graph, Oeso.ScientificObject.getURI(), OBJECT_TAXON,
                    "hasGermplasm " + species + " -> hasTaxon"));
        }
    }

    // ------------------------------------------------------------------ 4. checks only

    private void reportPlantMaterialWithNonPlantTaxon(Map<String, GeneticResourceRow> resources,
                                                       Map<String, String> taxa) throws Exception {
        Set<String> plantTypes = subClassesOf(Oeso.Germplasm);
        Map<String, String> kingdoms = new HashMap<>();
        Var graph = makeVar("g");
        Var taxon = makeVar("taxon");
        Var kingdom = makeVar("kingdom");
        SelectBuilder select = new SelectBuilder().setDistinct(true).addVar(taxon).addVar(kingdom);
        select.addGraph(graph, new WhereBuilder().addWhere(taxon, Oeso.belongsTo, kingdom));
        sparql.executeSelectQuery(select, result ->
                kingdoms.put(result.getStringValue("taxon"), result.getStringValue("kingdom")));

        for (GeneticResourceRow row : resources.values()) {
            String kingdomUri = kingdoms.get(taxa.get(row.uri));
            if (plantTypes.contains(row.type) && kingdomUri != null && !Oeso.Plantae.getURI().equals(kingdomUri)) {
                problem(row, "plant material attached to a taxon of kingdom " + kingdomUri);
            }
        }
    }

    // ------------------------------------------------------------------ helpers

    private Set<String> subClassesOf(Resource parent) throws Exception {
        Var type = makeVar("type");
        SelectBuilder select = new SelectBuilder().setDistinct(true).addVar(type)
                .addWhere(type, Ontology.subClassAny, parent);
        Set<String> types = new HashSet<>();
        sparql.executeSelectQuery(select, result -> types.add(result.getStringValue("type")));
        return types;
    }

    private void write(boolean withRenames) throws Exception {
        try {
            sparql.startTransaction();
            if (withRenames) {
                sparql.executeUpdateQuery(renameUpdate(Oeso.hasId, Oeso.hasCode));
                sparql.executeUpdateQuery(renameUpdate(Oeso.hasParentGermplasm, Oeso.hasParentGeneticResource));
            }
            executeData("DELETE DATA", deletes);
            executeData("INSERT DATA", inserts);
            sparql.commitTransaction();
        } catch (Exception e) {
            sparql.rollbackTransaction(e);
            throw e;
        }
    }

    private void executeData(String keyword, Map<String, List<String>> triplesByGraph) throws Exception {
        for (Map.Entry<String, List<String>> entry : triplesByGraph.entrySet()) {
            List<String> triples = entry.getValue();
            for (int start = 0; start < triples.size(); start += BATCH_SIZE) {
                List<String> batch = triples.subList(start, Math.min(start + BATCH_SIZE, triples.size()));
                sparql.executeUpdateQuery(keyword + " { GRAPH <" + entry.getKey() + "> { "
                        + String.join(" . ", batch) + " } }");
            }
        }
    }

    private void insert(String graph, String subject, Property property, String object) {
        inserts.computeIfAbsent(graph, g -> new ArrayList<>()).add(triple(subject, property, object));
    }

    private void delete(String graph, String subject, Property property, String object) {
        deletes.computeIfAbsent(graph, g -> new ArrayList<>()).add(triple(subject, property, object));
    }

    private static String triple(String subject, Property property, String object) {
        return "<" + subject + "> <" + property.getURI() + "> <" + object + ">";
    }

    private void problem(GeneticResourceRow row, String message) {
        row.inConflict = true;
        report.add(new ReportLine(row.uri, row.graph, row.type, PROBLEM, message));
    }

    private static void addIfPresent(Set<String> set, String value) {
        if (value != null) {
            set.add(value);
        }
    }

    private static String shortName(Property property) {
        return property.getLocalName();
    }

    private void writeReport() throws IOException {
        List<String> lines = new ArrayList<>();
        lines.add("uri;graph;type;action;detail");
        for (ReportLine line : report) {
            lines.add(String.join(";", line.uri(), line.graph(), line.type(), line.action(), csv(line.detail())));
        }
        Files.write(reportPath, lines, StandardCharsets.UTF_8);
    }

    private static String csv(String value) {
        return value == null ? "" : "\"" + value.replace("\"", "\"\"") + "\"";
    }

    /** One change or one case to correct by hand. */
    record ReportLine(String uri, String graph, String type, String action, String detail) {
    }

    private static final class GeneticResourceRow {
        final String uri;
        final String graph;
        final String type;
        final Set<String> taxa = new TreeSet<>();
        final Set<String> species = new TreeSet<>();
        /** Accession and variety. */
        final Set<String> sources = new TreeSet<>();
        boolean inConflict;

        GeneticResourceRow(String uri, String graph, String type) {
            this.uri = uri;
            this.graph = graph;
            this.type = type;
        }
    }

    private static final class ScientificObjectRow {
        final String uri;
        final String graph;
        final Set<String> taxa = new TreeSet<>();
        final Set<String> species = new TreeSet<>();
        final Set<String> resources = new TreeSet<>();
        final Set<String> migratedResources = new TreeSet<>();

        ScientificObjectRow(String uri, String graph) {
            this.uri = uri;
            this.graph = graph;
        }
    }
}
