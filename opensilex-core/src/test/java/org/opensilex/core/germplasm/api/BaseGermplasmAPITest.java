package org.opensilex.core.germplasm.api;

import org.opensilex.core.AbstractMongoIntegrationTest;
import org.opensilex.core.germplasm.bll.GermplasmLogic;
import org.opensilex.core.germplasm.dal.GermplasmDAO;
import org.opensilex.core.germplasm.dal.GermplasmModel;
import org.opensilex.core.ontology.Oeso;
import org.opensilex.core.taxon.api.TaxonAPI;
import org.opensilex.core.taxon.api.TaxonCreationDTO;
import org.opensilex.core.taxon.dal.TaxonModel;
import org.opensilex.sparql.model.SPARQLResourceModel;
import org.opensilex.integration.test.ServiceDescription;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

public class BaseGermplasmAPITest extends AbstractMongoIntegrationTest {

    public static final String path = "/core/germplasm";

    public static final String uriPath = path + "/{uri}";
    public static final String searchPath = path;
    public static final String createPath = path;
    public static final String updatePath = path;
    public static final String deletePath = path + "/{uri}";
    public static final String exportPath = path + "/export";

    public static final ServiceDescription get;
    public static final ServiceDescription search;
    public static final ServiceDescription create;
    public static final ServiceDescription update;
    public static final ServiceDescription delete;
    public static final ServiceDescription getAttributes;
    public static final ServiceDescription getAttributeValues;
    public static final ServiceDescription export;

    static {
        try {
            get = new ServiceDescription(
                    GermplasmAPI.class.getMethod("getGermplasm", URI.class),
                    path + "/{uri}"
            );
            search = new ServiceDescription(
                    GermplasmAPI.class.getMethod(
                            "searchGermplasm",
                            String.class, URI.class, String.class, String.class, Integer.class,
                            URI.class, URI.class, URI.class, URI.class , String.class, URI.class,
                            List.class,List.class,List.class, String.class,Boolean.class, List.class, int.class, int.class
                    ),
                    path
            );
            create = new ServiceDescription(
                    GermplasmAPI.class.getMethod(
                            "createGermplasm", GermplasmCreationDTO.class, Boolean.class
                    ),
                    path
            );
            update = new ServiceDescription(
                    GermplasmAPI.class.getMethod(
                            "updateGermplasm", GermplasmUpdateDTO.class
                    ),
                    path
            );
            delete = new ServiceDescription(
                    GermplasmAPI.class.getMethod(
                            "deleteGermplasm", URI.class
                    ),
                    path + "/{uri}"
            );
            getAttributes = new ServiceDescription(
                    GermplasmAPI.class.getMethod("getGermplasmAttributes"),
                    path + "/attributes"
            );
            getAttributeValues = new ServiceDescription(
                    GermplasmAPI.class.getMethod("getGermplasmAttributeValues", String.class, String.class, int.class, int.class),
                    path + "/attributes/{attribute}"
            );
            export = new ServiceDescription(
                    GermplasmAPI.class.getMethod("exportGermplasm", GermplasmSearchFilter.class),
                    exportPath
            );
        } catch (NoSuchMethodException e) {
            throw new RuntimeException(e);
        }
    }

    public static final String TAXA_PATH = TaxonAPI.PATH;

    /** Taxon names must be unique (the URI is built from the name). */
    private static final AtomicInteger TAXON_COUNTER = new AtomicInteger();

    /**
     * A species is a taxon: it is created with POST /core/taxa, never with the germplasm service.
     *
     * @return a plant species (kingdom Plantae) with a unique name
     */
    public static TaxonCreationDTO getCreationTaxonSpeciesDTO() {
        TaxonCreationDTO dto = new TaxonCreationDTO();
        dto.setType(URI.create(Oeso.Species.getURI()));
        dto.setName("Testus species" + TAXON_COUNTER.incrementAndGet());
        dto.setKingdom(URI.create(Oeso.Plantae.getURI()));
        return dto;
    }

    /**
     * @return a germplasm DTO with the species type, which the germplasm service must refuse
     */
    public static GermplasmCreationDTO getCreationSpeciesDTO() throws URISyntaxException {
        GermplasmCreationDTO germplasmDTO = new GermplasmCreationDTO();
        germplasmDTO.setName("testSpecies");
        germplasmDTO.setIsPublic(true);
        germplasmDTO.setRdfType(new URI(Oeso.Species.toString()));
        return germplasmDTO;
    }

    public static GermplasmCreationDTO getCreationVarietyDTO(URI speciesURI) throws URISyntaxException {
        return getCreationVarietyDTO(speciesURI, null);
    }

    public static GermplasmCreationDTO getCreationVarietyDTO(URI speciesURI, Map<String, String> metadatas) throws URISyntaxException {
        GermplasmCreationDTO germplasmDTO = new GermplasmCreationDTO();
        germplasmDTO.setName("testVariety");
        germplasmDTO.setIsPublic(true);
        germplasmDTO.setRdfType(new URI(Oeso.Variety.toString()));
        germplasmDTO.setSpecies(speciesURI);
        germplasmDTO.setMetadata(metadatas);
        return germplasmDTO;
    }

    protected GermplasmCreationDTO getCreationAccessionDTO(URI varietyURI) throws URISyntaxException {
        GermplasmCreationDTO germplasmDTO = new GermplasmCreationDTO();
        germplasmDTO.setName("testAccession");
        germplasmDTO.setRdfType(new URI(Oeso.Accession.toString()));
        germplasmDTO.setVariety(varietyURI);
        return germplasmDTO;
    }

    protected GermplasmCreationDTO getCreationLotDTO(URI accessionURI) throws URISyntaxException {
        GermplasmCreationDTO germplasmDTO = new GermplasmCreationDTO();
        germplasmDTO.setName("testLot");
        germplasmDTO.setRdfType(new URI(Oeso.PlantMaterialLot.toString()));
        germplasmDTO.setAccession(accessionURI);
        return germplasmDTO;
    }


    /**
     * @return the URI of a new plant species, created as a taxon
     */
    protected URI createSpecies() throws Exception {
        return extractUriFromResponse(getJsonPostResponseAsAdmin(target(TAXA_PATH), getCreationTaxonSpeciesDTO()));
    }
    protected URI createVariety(URI speciesUri) throws Exception {
        return new UserCallBuilder(create).setBody(getCreationVarietyDTO(speciesUri)).buildAdmin().executeCallAndReturnURI();
    }
    protected URI createAccession(URI varietyUri) throws Exception {
        return new UserCallBuilder(create).setBody(getCreationAccessionDTO(varietyUri)).buildAdmin().executeCallAndReturnURI();
    }

    /**
     * Taxa and germplasms share the germplasm graph: it is emptied after each test.
     */
    @Override
    protected List<Class<? extends SPARQLResourceModel>> getModelsToClean() {
        return List.of(GermplasmModel.class, TaxonModel.class);
    }

    /**
     * The germplasm checks are cached: the cache must not keep resources deleted with the graph.
     */
    @Override
    public void afterEach() throws Exception {
        super.afterEach();
        GermplasmLogic.clearCaches();
    }

    @Override
    protected List<String> getCollectionsToClearNames() {
        return List.of(GermplasmDAO.ATTRIBUTES_COLLECTION_NAME);
    }
}
