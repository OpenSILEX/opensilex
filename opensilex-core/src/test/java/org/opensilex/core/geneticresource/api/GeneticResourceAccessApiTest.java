//******************************************************************************
//                          GeneticResourceAccessApiTest.java
// OpenSILEX - Licence AGPL V3.0 - https://www.gnu.org/licenses/agpl-3.0.en.html
// Copyright © INRAE 2026.
//******************************************************************************
package org.opensilex.core.geneticresource.api;

import com.fasterxml.jackson.core.type.TypeReference;
import com.univocity.parsers.csv.CsvParser;
import org.apache.commons.collections4.CollectionUtils;
import org.bson.Document;
import org.junit.Before;
import org.junit.Test;
import org.opensilex.OpenSilex;
import org.opensilex.core.AbstractMongoIntegrationTest;
import org.opensilex.core.geneticresource.dal.GeneticResourceDAO;
import org.opensilex.core.geneticresource.dal.GeneticResourceModel;
import org.opensilex.core.germplasm.api.BaseGermplasmAPITest;
import org.opensilex.core.germplasm.api.GermplasmCreationDTO;
import org.opensilex.core.germplasm.api.GermplasmGetAllDTO;
import org.opensilex.core.germplasm.api.GermplasmGetSingleDTO;
import org.opensilex.core.germplasm.bll.GermplasmLogic;
import org.opensilex.core.group.GroupAPITest;
import org.opensilex.core.ontology.Oeso;
import org.opensilex.core.taxon.dal.TaxonDAO;
import org.opensilex.core.taxon.dal.TaxonModel;
import org.opensilex.integration.test.ServiceDescription;
import org.opensilex.security.account.api.AccountAPITest;
import org.opensilex.security.account.api.AccountCreationDTO;
import org.opensilex.security.account.dal.AccountDAO;
import org.opensilex.security.group.api.GroupCreationDTO;
import org.opensilex.security.group.api.GroupUserProfileDTO;
import org.opensilex.security.group.dal.GroupModel;
import org.opensilex.security.group.dal.GroupUserProfileModel;
import org.opensilex.security.profile.api.ProfileAPITest;
import org.opensilex.security.profile.api.ProfileCreationDTO;
import org.opensilex.security.profile.dal.ProfileModel;
import org.opensilex.server.response.PaginatedListResponse;
import org.opensilex.server.response.SingleObjectResponse;
import org.opensilex.sparql.deserializer.SPARQLDeserializers;
import org.opensilex.sparql.model.SPARQLLabel;
import org.opensilex.sparql.model.SPARQLResourceModel;
import org.opensilex.sparql.utils.URIEquator;
import org.opensilex.utils.ClassUtils;

import javax.ws.rs.core.MediaType;
import javax.ws.rs.core.Response;
import java.io.StringReader;
import java.lang.reflect.Method;
import java.net.URI;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Access rights of /core/genetic_resources, and the sharing of the same data with /core/germplasm.
 * <p>
 * Two users are in one group whose profile gives the genetic resource credentials only.
 * A third user is in no group: it has no credential.
 */
public class GeneticResourceAccessApiTest extends AbstractMongoIntegrationTest {

    private static final User USER_1 = new User("gr-user1@example.org", "user1");
    private static final User USER_2 = new User("gr-user2@example.org", "user2");
    private static final User USER_3 = new User("gr-user3@example.org", "user3");

    private static final String NS = "http://test.opensilex.org/";
    private static final URI VINIFERA = URI.create(NS + "taxon/vitis_vinifera");
    private static final URI COLI = URI.create(NS + "taxon/escherichia_coli");

    private static final ServiceDescription CREATE = service("createGeneticResource", GeneticResourceAPI.PATH);
    private static final ServiceDescription GET = service("getGeneticResource", GeneticResourceAPI.PATH + "/{uri}");
    private static final ServiceDescription SEARCH = service("searchGeneticResources", GeneticResourceAPI.PATH);
    private static final ServiceDescription UPDATE = service("updateGeneticResource", GeneticResourceAPI.PATH);
    private static final ServiceDescription DELETE = service("deleteGeneticResource", GeneticResourceAPI.PATH + "/{uri}");
    private static final ServiceDescription EXPORT = service("exportGeneticResources", GeneticResourceAPI.PATH + "/export");
    private static final ServiceDescription ATTRIBUTES = service("getAttributes", GeneticResourceAPI.PATH + "/attributes");

    private static final TypeReference<PaginatedListResponse<GeneticResourceGetListDTO>> LIST = new TypeReference<>() {
    };
    private static final TypeReference<SingleObjectResponse<Map<String, Object>>> ONE = new TypeReference<>() {
    };

    private final AccountDAO accountDAO = new AccountDAO(getSparqlService());
    private URI user1Uri;
    private URI user2Uri;
    private URI user3Uri;
    private URI groupUri;

    private URI adminPublic;
    private URI adminPrivate;
    private URI adminPrivateInGroup;
    private URI user1Private;
    private URI user2Private;


    @Before
    public void beforeTest() throws Exception {
        user1Uri = post(AccountAPITest.create, account(USER_1), null);
        user2Uri = post(AccountAPITest.create, account(USER_2), null);
        user3Uri = post(AccountAPITest.create, account(USER_3), null);
        ProfileCreationDTO profile = new ProfileCreationDTO();
        profile.setName("Genetic resource editor");
        profile.setCredentials(List.of(GeneticResourceAPI.CREDENTIAL_MODIFICATION_ID, GeneticResourceAPI.CREDENTIAL_DELETE_ID));
        URI profileUri = post(ProfileAPITest.create, profile, null);
        groupUri = post(GroupAPITest.create, group(Map.of(user1Uri, profileUri, user2Uri, profileUri)), null);

        TaxonDAO taxonDAO = new TaxonDAO(getSparqlService());
        taxonDAO.create(taxon(VINIFERA, "Vitis vinifera", Oeso.Plantae.getURI()));
        taxonDAO.create(taxon(COLI, "Escherichia coli", Oeso.Bacteria.getURI()));

        adminPublic = post(CREATE, strain("Admin public", true, List.of(), "admin-public"), null);
        adminPrivate = post(CREATE, strain("Admin private", false, List.of(), "admin-private"), null);
        adminPrivateInGroup = post(CREATE, strain("Admin private in group", false, List.of(groupUri), "admin-group"), null);
        user1Private = post(CREATE, strain("User 1 private", false, List.of(), "user1-private"), USER_1);
        user2Private = post(CREATE, strain("User 2 private", false, List.of(), "user2-private"), USER_2);
    }

    @Override
    public void afterEach() throws Exception {
        super.afterEach();
        // the attributes keep the publisher: delete them before the users
        getMongoDBService().getServiceV2().getDatabase().getCollection(GeneticResourceDAO.ATTRIBUTES_COLLECTION_NAME).deleteMany(new Document());
        accountDAO.delete(user1Uri, getOpensilex());
        accountDAO.delete(user2Uri, getOpensilex());
        accountDAO.delete(user3Uri, getOpensilex());
        GermplasmLogic.clearCaches();
    }

    @Override
    protected List<Class<? extends SPARQLResourceModel>> getModelsToClean() {
        return List.of(GroupUserProfileModel.class, GroupModel.class, ProfileModel.class, GeneticResourceModel.class, TaxonModel.class);
    }


    @Test
    public void adminSeesEverything() throws Exception {
        assertSameUris(List.of(adminPublic, adminPrivate, adminPrivateInGroup, user1Private, user2Private), search(null));
    }

    @Test
    public void aUserSeesPublicResourcesHisOwnAndThoseOfHisGroups() throws Exception {
        assertSameUris(List.of(adminPublic, adminPrivateInGroup, user2Private), search(USER_2));
    }

    @Test
    public void aUserCannotReadThePrivateResourceOfAnother() throws Exception {
        assertEquals(403, status(new UserCallBuilder(GET).setUriInPath(user1Private).setUser(USER_2).build()));
        assertEquals(200, status(new UserCallBuilder(GET).setUriInPath(adminPrivateInGroup).setUser(USER_2).build()));
    }

    @Test
    public void attributeKeysAndExportAreFilteredToo() throws Exception {
        try (Response response = new UserCallBuilder(ATTRIBUTES).setUser(USER_2).build().executeCall()) {
            String keys = response.readEntity(String.class);
            assertTrue(keys, keys.contains("admin-public") && keys.contains("admin-group") && keys.contains("user2-private"));
            assertFalse(keys, keys.contains("admin-private") || keys.contains("user1-private"));
        }

        try (Response response = new UserCallBuilder(EXPORT).setUser(USER_2).setBody(new GeneticResourceExportDTO())
                .setResponseMediaTypes(List.of(MediaType.APPLICATION_OCTET_STREAM_TYPE)).build().executeCall()) {
            assertEquals(200, response.getStatus());
            CsvParser parser = new CsvParser(ClassUtils.getCSVParserDefaultSettings());
            List<URI> exported = parser.parseAllRecords(new StringReader(response.readEntity(String.class))).stream()
                    .skip(1)
                    .map(record -> URI.create(record.getString("uri")))
                    .toList();
            assertSameUris(List.of(adminPublic, adminPrivateInGroup, user2Private), exported);
        }
    }


    @Test
    public void aUserCanUpdateAResourceOfHisGroupButNotThePrivateOneOfAnother() throws Exception {
        assertEquals(200, status(new UserCallBuilder(UPDATE).setUser(USER_2).setBody(update(adminPrivateInGroup, "Renamed")).build()));
        assertEquals(400, status(new UserCallBuilder(UPDATE).setUser(USER_2).setBody(update(user1Private, "Renamed")).build()));
    }

    @Test
    public void aUserCannotDeleteThePrivateResourceOfAnother() throws Exception {
        assertEquals(403, status(new UserCallBuilder(DELETE).setUriInPath(user1Private).setUser(USER_2).build()));
        assertEquals(200, status(new UserCallBuilder(DELETE).setUriInPath(user2Private).setUser(USER_2).build()));
    }

    @Test
    public void credentialsAreThoseOfTheGeneticResourceGroup() throws Exception {
        assertEquals(403, status(new UserCallBuilder(CREATE).setUser(USER_3).setBody(strain("Refused", true, List.of(), "x")).build()));
        assertEquals(403, status(new UserCallBuilder(BaseGermplasmAPITest.create).setUser(USER_1)
                .setBody(germplasmVariety("Syrah")).build()));
    }


    @Test
    public void aGermplasmIsReadAndSearchedAsAGeneticResource() throws Exception {
        URI variety = post(BaseGermplasmAPITest.create, germplasmVariety("Syrah"), null);

        Map<String, Object> resource = readGeneticResource(variety);
        assertEquals("Syrah", resource.get("name"));
        assertTrue(SPARQLDeserializers.compareURIs(VINIFERA.toString(), resource.get("taxon").toString()));
        assertEquals(Map.of("color", "black"), resource.get("metadata"));

        List<GeneticResourceGetListDTO> germplasms = new UserCallBuilder(SEARCH).addParam("rdf_type", Oeso.Germplasm.getURI())
                .buildAdmin().executeCallAndDeserialize(LIST).getDeserializedResponse().getResult();
        assertSameUris(List.of(variety), germplasms.stream().map(GeneticResourceGetListDTO::getUri).toList());
    }

    @Test
    public void aPlantResourceIsReadAndUpdatedAsAGermplasm() throws Exception {
        GeneticResourceCreationDTO dto = new GeneticResourceCreationDTO();
        dto.setName("Syrah");
        dto.setRdfType(URI.create(Oeso.Variety.getURI()));
        dto.setTaxon(VINIFERA);
        dto.setMetadata(Map.of("color", "black"));
        URI variety = post(CREATE, dto, null);

        GermplasmGetSingleDTO germplasm = readGermplasm(variety);
        assertEquals("Syrah", germplasm.getName());
        assertTrue(SPARQLDeserializers.compareURIs(VINIFERA, germplasm.getSpecies()));
        assertEquals(Map.of("color", "black"), germplasm.getMetadata());

        assertEquals(200, status(new UserCallBuilder(UPDATE).setBody(update(variety, "Shiraz")).buildAdmin()));
        assertEquals("Shiraz", readGermplasm(variety).getName());
    }

    @Test
    public void aGermplasmCannotBeDeletedWhileAGeneticResourceDerivesFromIt() throws Exception {
        URI variety = post(BaseGermplasmAPITest.create, germplasmVariety("Syrah"), null);
        GeneticResourceCreationDTO accession = new GeneticResourceCreationDTO();
        accession.setName("Syrah 1");
        accession.setRdfType(URI.create(Oeso.Accession.getURI()));
        accession.setTaxon(VINIFERA);
        accession.setVariety(variety);
        post(CREATE, accession, null);

        assertEquals(400, status(new UserCallBuilder(BaseGermplasmAPITest.delete).setUriInPath(variety).buildAdmin()));
    }

    @Test
    public void theGermplasmServiceDoesNotListOtherKingdoms() throws Exception {
        URI variety = post(BaseGermplasmAPITest.create, germplasmVariety("Syrah"), null);

        List<GermplasmGetAllDTO> germplasms = new UserCallBuilder(BaseGermplasmAPITest.search).buildAdmin()
                .executeCallAndDeserialize(new TypeReference<PaginatedListResponse<GermplasmGetAllDTO>>() {
                }).getDeserializedResponse().getResult();
        assertSameUris(List.of(variety), germplasms.stream().map(GermplasmGetAllDTO::getUri).toList());
    }


    private static ServiceDescription service(String methodName, String path) {
        Method method = Arrays.stream(GeneticResourceAPI.class.getMethods())
                .filter(m -> m.getName().equals(methodName))
                .findFirst()
                .orElseThrow();
        return new ServiceDescription(method, path);
    }

    private URI post(ServiceDescription service, Object body, User user) throws Exception {
        UserCallBuilder builder = new UserCallBuilder(service).setBody(body);
        return (user == null ? builder.buildAdmin() : builder.setUser(user).build()).executeCallAndReturnURI();
    }

    private static int status(UserCall call) throws Exception {
        try (Response response = call.executeCall()) {
            return response.getStatus();
        }
    }

    private List<URI> search(User user) throws Exception {
        UserCallBuilder builder = new UserCallBuilder(SEARCH).addParam("page_size", 0);
        UserCall call = user == null ? builder.buildAdmin() : builder.setUser(user).build();
        return call.executeCallAndDeserialize(LIST).getDeserializedResponse().getResult().stream()
                .map(GeneticResourceGetListDTO::getUri)
                .toList();
    }

    private Map<String, Object> readGeneticResource(URI uri) throws Exception {
        return new UserCallBuilder(GET).setUriInPath(uri).buildAdmin().executeCallAndDeserialize(ONE).getDeserializedResponse().getResult();
    }

    private GermplasmGetSingleDTO readGermplasm(URI uri) throws Exception {
        return new UserCallBuilder(BaseGermplasmAPITest.get).setUriInPath(uri).buildAdmin()
                .executeCallAndDeserialize(new TypeReference<SingleObjectResponse<GermplasmGetSingleDTO>>() {
                }).getDeserializedResponse().getResult();
    }

    /**
     * The update DTO of a stored resource, with a new name (the other fields are read back).
     */
    private GeneticResourceUpdateDTO update(URI uri, String newName) throws Exception {
        Map<String, Object> stored = readGeneticResource(uri);
        GeneticResourceUpdateDTO dto = new GeneticResourceUpdateDTO();
        dto.setUri(uri.toString());
        dto.setName(newName);
        dto.setRdfType(URI.create(stored.get("rdf_type").toString()));
        dto.setTaxon(URI.create(stored.get("taxon").toString()));
        dto.setIsPublic((Boolean) stored.get("is_public"));
        @SuppressWarnings("unchecked")
        List<String> groups = (List<String>) stored.get("groups");
        dto.setGroups(groups.stream().map(URI::create).toList());
        return dto;
    }

    private static GeneticResourceCreationDTO strain(String name, boolean isPublic, List<URI> groups, String attribute) {
        GeneticResourceCreationDTO dto = new GeneticResourceCreationDTO();
        dto.setName(name);
        dto.setRdfType(URI.create(Oeso.Strain.getURI()));
        dto.setTaxon(COLI);
        dto.setIsPublic(isPublic);
        dto.setGroups(groups);
        dto.setMetadata(Map.of(attribute, "value"));
        return dto;
    }

    private static GermplasmCreationDTO germplasmVariety(String name) {
        GermplasmCreationDTO dto = new GermplasmCreationDTO();
        dto.setName(name);
        dto.setRdfType(URI.create(Oeso.Variety.getURI()));
        dto.setSpecies(VINIFERA);
        dto.setMetadata(Map.of("color", "black"));
        return dto;
    }

    private static AccountCreationDTO account(User user) {
        AccountCreationDTO dto = new AccountCreationDTO();
        dto.setEmail(user.mail());
        dto.setPassword(user.password());
        dto.setLanguage(OpenSilex.DEFAULT_LANGUAGE);
        return dto;
    }

    private static GroupCreationDTO group(Map<URI, URI> profileByUser) {
        GroupCreationDTO dto = new GroupCreationDTO();
        dto.setName("Genetic resource group");
        dto.setDescription("Test group");
        dto.setUserProfiles(profileByUser.entrySet().stream().map(entry -> {
            GroupUserProfileDTO userProfile = new GroupUserProfileDTO();
            userProfile.setUserURI(entry.getKey());
            userProfile.setProfileURI(entry.getValue());
            return userProfile;
        }).toList());
        return dto;
    }

    private static TaxonModel taxon(URI uri, String name, String kingdom) {
        TaxonModel taxon = new TaxonModel(uri);
        taxon.setType(URI.create(Oeso.Species.getURI()));
        taxon.setLabel(new SPARQLLabel(name, ""));
        taxon.setKingdom(URI.create(kingdom));
        return taxon;
    }

    private static void assertSameUris(List<URI> expected, List<URI> actual) {
        assertTrue("expected " + expected + " but was " + actual, CollectionUtils.isEqualCollection(expected, actual, new URIEquator()));
    }
}
