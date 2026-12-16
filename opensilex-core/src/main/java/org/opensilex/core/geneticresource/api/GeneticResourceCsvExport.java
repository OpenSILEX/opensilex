//******************************************************************************
//                          GeneticResourceCsvExport.java
// OpenSILEX - Licence AGPL V3.0 - https://www.gnu.org/licenses/agpl-3.0.en.html
// Copyright © INRAE 2026.
//******************************************************************************
package org.opensilex.core.geneticresource.api;

import com.fasterxml.jackson.dataformat.csv.CsvMapper;
import com.fasterxml.jackson.dataformat.csv.CsvSchema;
import org.opensilex.core.geneticresource.dal.GeneticResourceModel;
import org.opensilex.sparql.model.SPARQLResourceModel;

import java.io.IOException;
import java.net.URI;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * @author efernandez
 * Writes genetic resources as CSV: one line per resource, the same column names as the JSON fields
 * (so that an exported file can be imported again), then one column per attribute.
 * A field with many values (synonyms, sources, parents, groups) is written in one cell, values separated by {@link #SEPARATOR}.
 */
public final class GeneticResourceCsvExport {

    public static final String SEPARATOR = "|";

    private static final List<Column> COLUMNS = List.of(
            new Column("uri", m -> text(m.getUri())),
            new Column("rdf_type", m -> text(m.getType())),
            new Column("rdf_type_name", m -> m.getTypeLabel() == null ? null : m.getTypeLabel().getDefaultValue()),
            new Column("name", GeneticResourceModel::getName),
            new Column("synonyms", m -> join(m.getSynonyms())),
            new Column("code", GeneticResourceModel::getCode),
            new Column("taxon", m -> m.getTaxon() == null ? null : text(m.getTaxon().getUri())),
            new Column("taxon_name", m -> m.getTaxon() == null ? null : m.getTaxon().getName()),
            new Column("sources", m -> uris(m.getSources())),
            new Column("variety", m -> m.getVariety() == null ? null : text(m.getVariety().getUri())),
            new Column("accession", m -> m.getAccession() == null ? null : text(m.getAccession().getUri())),
            new Column("parents", m -> uris(m.getParents())),
            new Column("parents_m", m -> uris(m.getParentsM())),
            new Column("parents_f", m -> uris(m.getParentsF())),
            new Column("institute", GeneticResourceModel::getInstitute),
            new Column("production_year", m -> text(m.getProductionYear())),
            new Column("description", GeneticResourceModel::getComment),
            new Column("website", m -> text(m.getWebsite())),
            new Column("ncbi_assembly_id", GeneticResourceModel::getNcbiAssemblyId),
            new Column("is_public", m -> String.valueOf(m.getIsPublic() == null || m.getIsPublic())),
            new Column("groups", m -> uris(m.getGroups()))
    );

    private GeneticResourceCsvExport() {
    }

    public static String write(List<GeneticResourceModel> resources) throws IOException {
        TreeSet<String> attributes = new TreeSet<>();
        for (GeneticResourceModel resource : resources) {
            if (resource.getMetadata() != null && resource.getMetadata().getAttributes() != null) {
                attributes.addAll(resource.getMetadata().getAttributes().keySet());
            }
        }

        List<List<String>> rows = new ArrayList<>();
        List<String> header = new ArrayList<>(COLUMNS.stream().map(Column::name).toList());
        header.addAll(attributes);
        rows.add(header);
        for (GeneticResourceModel resource : resources) {
            List<String> row = new ArrayList<>();
            COLUMNS.forEach(column -> row.add(Objects.toString(column.value().apply(resource), "")));
            Map<String, String> values = resource.getMetadata() == null ? Map.of() : resource.getMetadata().getAttributes();
            attributes.forEach(attribute -> row.add(Objects.toString(values.get(attribute), "")));
            rows.add(row);
        }
        return new CsvMapper().writer(CsvSchema.emptySchema()).writeValueAsString(rows);
    }

    private static String text(Object value) {
        return value == null ? null : value.toString();
    }

    private static String join(Collection<String> values) {
        return values == null || values.isEmpty() ? null : String.join(SEPARATOR, values);
    }

    private static String uris(Collection<? extends SPARQLResourceModel> models) {
        if (models == null) {
            return null;
        }
        return join(models.stream().map(SPARQLResourceModel::getUri).filter(Objects::nonNull).map(URI::toString)
                .collect(Collectors.toList()));
    }

    private record Column(String name, Function<GeneticResourceModel, String> value) {
    }
}
