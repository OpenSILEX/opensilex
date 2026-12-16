//******************************************************************************
//                          GeneticResourceAPI.java
// OpenSILEX - Licence AGPL V3.0 - https://www.gnu.org/licenses/agpl-3.0.en.html
// Copyright © INRAE 2026.
//******************************************************************************
package org.opensilex.core.geneticresource.api;

import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import io.swagger.annotations.ApiParam;
import io.swagger.annotations.ApiResponse;
import io.swagger.annotations.ApiResponses;
import org.opensilex.core.geneticresource.bll.GeneticResourceLogic;
import org.opensilex.core.geneticresource.dal.GeneticResourceModel;
import org.opensilex.core.geneticresource.dal.GeneticResourceSearchFilter;
import org.opensilex.core.ontology.Oeso;
import org.opensilex.core.utils.StringURIsListDTO;
import org.opensilex.nosql.mongodb.service.v2.MongoDBServiceV2;
import org.opensilex.security.account.dal.AccountDAO;
import org.opensilex.security.account.dal.AccountModel;
import org.opensilex.security.authentication.ApiCredential;
import org.opensilex.security.authentication.ApiCredentialGroup;
import org.opensilex.security.authentication.ApiProtected;
import org.opensilex.security.authentication.injection.CurrentUser;
import org.opensilex.security.user.api.UserGetDTO;
import org.opensilex.server.exceptions.NotFoundURIException;
import org.opensilex.server.exceptions.multipleError.MultipleCreateUpdateErrorObject;
import org.opensilex.server.exceptions.multipleError.MultipleErrorListException;
import org.opensilex.server.exceptions.multipleError.MultipleErrorObjectList;
import org.opensilex.server.response.ErrorDTO;
import org.opensilex.server.response.ObjectUriResponse;
import org.opensilex.server.response.PaginatedListResponse;
import org.opensilex.server.response.SingleObjectResponse;
import org.opensilex.server.response.multipleError.MultipleErrorResponse;
import org.opensilex.server.rest.validation.ValidURI;
import org.opensilex.sparql.SPARQLModule;
import org.opensilex.sparql.model.SPARQLTreeListModel;
import org.opensilex.sparql.ontology.dal.ClassModel;
import org.opensilex.sparql.response.CreatedUriResponse;
import org.opensilex.sparql.response.ResourceTreeDTO;
import org.opensilex.sparql.response.ResourceTreeResponse;
import org.opensilex.sparql.service.SPARQLService;
import org.opensilex.utils.ListWithPagination;
import org.opensilex.utils.OrderBy;

import javax.inject.Inject;
import javax.validation.Valid;
import javax.validation.constraints.Min;
import javax.validation.constraints.NotEmpty;
import javax.validation.constraints.NotNull;
import javax.ws.rs.Consumes;
import javax.ws.rs.DELETE;
import javax.ws.rs.DefaultValue;
import javax.ws.rs.GET;
import javax.ws.rs.POST;
import javax.ws.rs.PUT;
import javax.ws.rs.Path;
import javax.ws.rs.PathParam;
import javax.ws.rs.Produces;
import javax.ws.rs.QueryParam;
import javax.ws.rs.core.MediaType;
import javax.ws.rs.core.Response;
import java.net.URI;
import java.net.URISyntaxException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * @author efernandez
 * Genetic resources of every kingdom
 * <p>
 * The germplasms are genetic resources: this service reads and writes them too, with the same data as
 * {@code /core/germplasm}.
 */
@Api(GeneticResourceAPI.CREDENTIAL_GROUP_ID)
@Path(GeneticResourceAPI.PATH)
@ApiCredentialGroup(
        groupId = GeneticResourceAPI.CREDENTIAL_GROUP_ID,
        groupLabelKey = GeneticResourceAPI.CREDENTIAL_GROUP_LABEL_KEY
)
public class GeneticResourceAPI {

    public static final String PATH = "/core/genetic_resources";

    public static final String CREDENTIAL_GROUP_ID = "Genetic resources";
    public static final String CREDENTIAL_GROUP_LABEL_KEY = "credential-groups.genetic-resources";
    public static final String CREDENTIAL_MODIFICATION_ID = "genetic-resource-modification";
    public static final String CREDENTIAL_MODIFICATION_LABEL_KEY = "credential.default.modification";
    public static final String CREDENTIAL_DELETE_ID = "genetic-resource-delete";
    public static final String CREDENTIAL_DELETE_LABEL_KEY = "credential.default.delete";

    private static final String EXAMPLE_URI = "http://opensilex.test/id/germplasm/strain.k-12";
    private static final String EXAMPLE_TYPE = "http://www.opensilex.org/vocabulary/oeso#Strain";
    private static final String EXAMPLE_KINGDOM = "http://www.opensilex.org/vocabulary/oeso#Bacteria";

    @Inject
    private SPARQLService sparql;

    @Inject
    private MongoDBServiceV2 nosql;

    @CurrentUser
    AccountModel currentUser;

    private GeneticResourceLogic logic() {
        return new GeneticResourceLogic(sparql, nosql, currentUser);
    }

  

    @POST
    @ApiOperation("Add a genetic resource")
    @ApiProtected
    @ApiCredential(credentialId = CREDENTIAL_MODIFICATION_ID, credentialLabelKey = CREDENTIAL_MODIFICATION_LABEL_KEY)
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    @ApiResponses(value = {
            @ApiResponse(code = 201, message = "Genetic resource created", response = URI.class),
            @ApiResponse(code = 400, message = "Invalid genetic resource", response = MultipleErrorResponse.class)})
    public Response createGeneticResource(
            @ApiParam("Genetic resource description") @NotNull @Valid GeneticResourceCreationDTO dto,
            @ApiParam(value = "Only check, do not create", example = "false") @DefaultValue("false") @QueryParam("check_only") Boolean checkOnly
    ) throws Exception {
        return writeAll(List.of(dto), checkOnly, false);
    }

    /**
     * Creates the new resources and updates the existing ones (CSV import): nothing is written if one is invalid,
     * and the errors of every line are returned at once, with the line index.
     */
    @POST
    @Path("import")
    @ApiOperation("Add or update many genetic resources")
    @ApiProtected
    @ApiCredential(credentialId = CREDENTIAL_MODIFICATION_ID, credentialLabelKey = CREDENTIAL_MODIFICATION_LABEL_KEY)
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    @ApiResponses(value = {
            @ApiResponse(code = 201, message = "Genetic resources created or updated", response = URI.class, responseContainer = "List"),
            @ApiResponse(code = 400, message = "Invalid genetic resources", response = MultipleErrorResponse.class)})
    public Response importGeneticResources(
            @ApiParam("Genetic resources") @NotNull List<GeneticResourceCreationDTO> dtos,
            @ApiParam(value = "Only check, do not write", example = "false") @DefaultValue("false") @QueryParam("check_only") Boolean checkOnly
    ) throws Exception {
        return writeAll(dtos, checkOnly, true);
    }

    @PUT
    @ApiOperation("Update a genetic resource")
    @ApiProtected
    @ApiCredential(credentialId = CREDENTIAL_MODIFICATION_ID, credentialLabelKey = CREDENTIAL_MODIFICATION_LABEL_KEY)
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    @ApiResponses(value = {
            @ApiResponse(code = 200, message = "Genetic resource updated", response = URI.class),
            @ApiResponse(code = 400, message = "Invalid genetic resource", response = MultipleErrorResponse.class),
            @ApiResponse(code = 404, message = "Genetic resource not found", response = ErrorDTO.class)})
    public Response updateGeneticResource(
            @ApiParam("Genetic resource description") @NotNull @Valid GeneticResourceUpdateDTO dto
    ) throws Exception {
        Map<GeneticResourceModel, List<String>> conversionErrors = new IdentityHashMap<>();
        GeneticResourceModel model = toModels(List.of(dto), conversionErrors).get(0);
        GeneticResourceLogic logic = logic();
        if (!conversionErrors.isEmpty()) {
            return checkResponse(logic, List.of(model), true, conversionErrors);
        }
        model = logic.update(model);
        return new ObjectUriResponse(Response.Status.OK, model.getUri()).getResponse();
    }

    @DELETE
    @Path("{uri}")
    @ApiOperation("Delete a genetic resource")
    @ApiProtected
    @ApiCredential(credentialId = CREDENTIAL_DELETE_ID, credentialLabelKey = CREDENTIAL_DELETE_LABEL_KEY)
    @Produces(MediaType.APPLICATION_JSON)
    @ApiResponses(value = {
            @ApiResponse(code = 200, message = "Genetic resource deleted", response = URI.class),
            @ApiResponse(code = 400, message = "Another genetic resource derives from it", response = ErrorDTO.class),
            @ApiResponse(code = 404, message = "Genetic resource not found", response = ErrorDTO.class)})
    public Response deleteGeneticResource(
            @ApiParam(value = "Genetic resource URI", example = EXAMPLE_URI, required = true) @PathParam("uri") @NotNull @ValidURI URI uri
    ) throws Exception {
        logic().delete(uri);
        return new ObjectUriResponse(Response.Status.OK, uri).getResponse();
    }



    @GET
    @Path("{uri}")
    @ApiOperation("Get a genetic resource")
    @ApiProtected
    @Produces(MediaType.APPLICATION_JSON)
    @ApiResponses(value = {
            @ApiResponse(code = 200, message = "Genetic resource", response = GeneticResourceGetDTO.class),
            @ApiResponse(code = 403, message = "Private genetic resource of another user", response = ErrorDTO.class),
            @ApiResponse(code = 404, message = "Genetic resource not found", response = ErrorDTO.class)})
    public Response getGeneticResource(
            @ApiParam(value = "Genetic resource URI", example = EXAMPLE_URI, required = true) @PathParam("uri") @NotNull @ValidURI URI uri
    ) throws Exception {
        GeneticResourceModel model = logic().get(uri, true);
        if (model == null) {
            throw new NotFoundURIException("Genetic resource URI not found: ", uri);
        }
        GeneticResourceGetDTO dto = GeneticResourceGetDTO.fromModel(model);
        if (model.getPublisher() != null) {
            AccountModel publisher = new AccountDAO(sparql).get(model.getPublisher());
            if (publisher != null) {
                dto.setPublisher(UserGetDTO.fromModel(publisher));
            }
        }
        return new SingleObjectResponse<>(dto).getResponse();
    }

    @POST
    @Path("by_uris")
    @ApiOperation("Get genetic resources by their URIs")
    @ApiProtected
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    @ApiResponses(value = {
            @ApiResponse(code = 200, message = "The genetic resources the user can see", response = GeneticResourceGetListDTO.class,
                    responseContainer = "List")})
    public Response getGeneticResourcesByUris(
            @ApiParam(value = "Genetic resource URIs", required = true) @NotNull List<URI> uris
    ) throws Exception {
        GeneticResourceSearchFilter filter = new GeneticResourceSearchFilter().setUris(uris);
        filter.setPageSize(0);
        filter.setLang(currentUser.getLanguage());
        List<GeneticResourceGetListDTO> dtos = logic().search(filter, false, false).getList().stream()
                .map(GeneticResourceGetListDTO::fromModel)
                .toList();
        return new PaginatedListResponse<>(dtos).getResponse();
    }

    @GET
    @ApiOperation("Search genetic resources")
    @ApiProtected
    @Produces(MediaType.APPLICATION_JSON)
    @ApiResponses(value = {
            @ApiResponse(code = 200, message = "Genetic resources", response = GeneticResourceGetListDTO.class, responseContainer = "List")})
    public Response searchGeneticResources(
            @ApiParam(value = "Regex on the URI", example = EXAMPLE_URI) @QueryParam("uri") String uri,
            @ApiParam(value = "Type, sub-types included", example = EXAMPLE_TYPE) @QueryParam("rdf_type") @ValidURI URI type,
            @ApiParam(value = "Regex on the name and synonyms", example = "K-12") @QueryParam("name") String name,
            @ApiParam(value = "Regex on the code") @QueryParam("code") String code,
            @ApiParam(value = "Taxon URI") @QueryParam("taxon") @ValidURI URI taxon,
            @ApiParam(value = "Kingdom of the taxon", example = EXAMPLE_KINGDOM) @QueryParam("kingdom") @ValidURI URI kingdom,
            @ApiParam(value = "The variety and the resources derived from it") @QueryParam("variety") @ValidURI URI variety,
            @ApiParam(value = "The accession and the resources derived from it") @QueryParam("accession") @ValidURI URI accession,
            @ApiParam(value = "Resources derived from this one (any derivation link)") @QueryParam("source") @ValidURI URI source,
            @ApiParam(value = "Regex on the institute") @QueryParam("institute") String institute,
            @ApiParam(value = "Production year", example = "2020") @QueryParam("production_year") Integer productionYear,
            @ApiParam(value = "Used by a scientific object of this experiment") @QueryParam("experiment") @ValidURI URI experiment,
            @ApiParam(value = "Germplasm group") @QueryParam("group") @ValidURI URI group,
            @ApiParam(value = "Parents (sex given or not)") @QueryParam("parents") List<URI> parents,
            @ApiParam(value = "Male parents") @QueryParam("parents_m") List<URI> parentsM,
            @ApiParam(value = "Female parents") @QueryParam("parents_f") List<URI> parentsF,
            @ApiParam(value = "Attributes filter (MongoDB query)", example = "{\"origin\": \"lab\"}") @QueryParam("metadata") String metadata,
            @ApiParam(value = "Public (true) or private (false) resources") @QueryParam("is_public") Boolean isPublic,
            @ApiParam(value = "Sort, as fieldName=asc|desc", example = "name=asc")
            @DefaultValue("name=asc") @QueryParam("order_by") List<OrderBy> orderBy,
            @ApiParam(value = "Page number", example = "0") @QueryParam("page") @DefaultValue("0") @Min(0) int page,
            @ApiParam(value = "Page size", example = "20") @QueryParam("page_size") @DefaultValue("20") @Min(0) int pageSize
    ) throws Exception {
        GeneticResourceSearchFilter filter = new GeneticResourceSearchFilter()
                .setUri(uri)
                .setType(type)
                .setName(name)
                .setCode(code)
                .setTaxon(taxon)
                .setKingdom(kingdom)
                .setVariety(variety)
                .setAccession(accession)
                .setSource(source)
                .setInstitute(institute)
                .setProductionYear(productionYear)
                .setExperiment(experiment)
                .setGroup(group)
                .setParents(parents)
                .setParentsM(parentsM)
                .setParentsF(parentsF)
                .setMetadata(metadata)
                .setIsPublic(isPublic);
        filter.setOrderByList(orderBy)
                .setPage(page)
                .setPageSize(pageSize)
                .setLang(currentUser.getLanguage());

        ListWithPagination<GeneticResourceGetListDTO> dtos = logic().search(filter, false, false)
                .convert(GeneticResourceGetListDTO.class, GeneticResourceGetListDTO::fromModel);
        return new PaginatedListResponse<>(dtos).getResponse();
    }

    @POST
    @Path("export")
    @ApiOperation("Export genetic resources as CSV")
    @ApiProtected
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_OCTET_STREAM)
    @ApiResponses(value = {@ApiResponse(code = 200, message = "CSV file")})
    public Response exportGeneticResources(
            @ApiParam("Resources to export") @NotNull GeneticResourceExportDTO dto
    ) throws Exception {
        GeneticResourceSearchFilter filter = dto.toFilter();
        filter.setLang(currentUser.getLanguage());
        List<GeneticResourceModel> resources = logic().search(filter, true, true).getList();

        String fileName = "export_genetic_resources_" + DateTimeFormatter.ofPattern("yyyyMMdd").format(LocalDate.now()) + ".csv";
        return Response.ok(GeneticResourceCsvExport.write(resources), MediaType.APPLICATION_OCTET_STREAM)
                .header("Content-Disposition", "attachment; filename=\"" + fileName + "\"")
                .build();
    }

    @GET
    @Path("types")
    @ApiOperation("Get the genetic resource types (sub-classes of GeneticResource, custom types included)")
    @ApiProtected
    @Produces(MediaType.APPLICATION_JSON)
    @ApiResponses(value = {
            @ApiResponse(code = 200, message = "Types tree", response = ResourceTreeDTO.class, responseContainer = "List")})
    public Response getGeneticResourceTypes() throws Exception {
        SPARQLTreeListModel<ClassModel> tree = SPARQLModule.getOntologyStoreInstance()
                .searchSubClasses(URI.create(Oeso.GeneticResource.getURI()), null, currentUser.getLanguage(), false);
        return new ResourceTreeResponse(ResourceTreeDTO.fromResourceTree(tree)).getResponse();
    }

    @GET
    @Path("attributes")
    @ApiOperation("Get the attribute keys of the genetic resources the user can see")
    @ApiProtected
    @Produces(MediaType.APPLICATION_JSON)
    @ApiResponses(value = {
            @ApiResponse(code = 200, message = "Attribute keys", response = String.class, responseContainer = "List")})
    public Response getAttributes() throws Exception {
        Set<String> attributes = logic().getDistinctAttributes();
        return new SingleObjectResponse<>(attributes).getResponse();
    }

    @GET
    @Path("attributes/{attribute}")
    @ApiOperation("Get the values of an attribute")
    @ApiProtected
    @Produces(MediaType.APPLICATION_JSON)
    @ApiResponses(value = {
            @ApiResponse(code = 200, message = "Attribute values", response = String.class, responseContainer = "List")})
    public Response getAttributeValues(
            @ApiParam(value = "Attribute key", required = true) @PathParam("attribute") @NotNull @NotEmpty String attribute,
            @ApiParam(value = "Regex on the value", example = ".*") @QueryParam("attribute_value") String value,
            @ApiParam(value = "Page number", example = "0") @QueryParam("page") @DefaultValue("0") @Min(0) int page,
            @ApiParam(value = "Page size", example = "20") @QueryParam("page_size") @DefaultValue("20") @Min(0) int pageSize
    ) throws Exception {
        Set<String> values = logic().getDistinctAttributeValues(attribute, value, page, pageSize);
        return new SingleObjectResponse<>(values).getResponse();
    }

    /**
     * Empty or invalid URIs are ignored.
     */
    @POST
    @Path("check")
    @ApiOperation("Get the existing genetic resources among URIs")
    @ApiProtected
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    @ApiResponses(value = {
            @ApiResponse(code = 200, message = "Existing URIs", response = URI.class, responseContainer = "List")})
    public Response checkGeneticResourcesExist(
            @ApiParam(value = "URIs to check", required = true) @NotNull StringURIsListDTO uris
    ) throws Exception {
        List<URI> parsed = new ArrayList<>();
        for (String uri : uris.getUris()) {
            try {
                parsed.add(new URI(uri));
            } catch (URISyntaxException ignored) {
                // not a URI: it cannot exist
            }
        }
        Collection<URI> existing = logic().getExistingUris(parsed);
        return new PaginatedListResponse<>(new ArrayList<>(existing)).getResponse();
    }



    /**
     * Converts, checks then writes. A URI that cannot be parsed and an invalid relation are reported on their line
     * with the other errors.
     *
     * @param upsert true to update the existing resources (import); false to create only
     */
    private Response writeAll(List<GeneticResourceCreationDTO> dtos, boolean checkOnly, boolean upsert) throws Exception {
        Map<GeneticResourceModel, List<String>> conversionErrors = new IdentityHashMap<>();
        List<GeneticResourceModel> models = toModels(dtos, conversionErrors);

        GeneticResourceLogic logic = logic();
        if (checkOnly || !conversionErrors.isEmpty()) {
            return checkResponse(logic, models, upsert, conversionErrors);
        }

        try {
            if (!upsert) {
                return new CreatedUriResponse(logic.create(models.get(0)).getUri()).getResponse();
            }
            List<URI> uris = logic.upsert(models).stream().map(GeneticResourceModel::getUri).toList();
            return new CreatedUriResponse(uris).getResponse();
        } catch (MultipleErrorListException e) {
            return e.getResponse();
        }
    }

    /**
     * @param conversionErrors filled with the errors found during the conversion, by model
     */
    private List<GeneticResourceModel> toModels(List<? extends GeneticResourceCreationDTO> dtos,
                                                Map<GeneticResourceModel, List<String>> conversionErrors) throws Exception {
        GeneticResourceRelationConverter relationConverter = new GeneticResourceRelationConverter(sparql, currentUser.getLanguage());
        List<GeneticResourceModel> models = new ArrayList<>(dtos.size());
        for (GeneticResourceCreationDTO dto : dtos) {
            List<String> errors = new ArrayList<>();
            GeneticResourceModel model;
            try {
                model = dto.newModel();
            } catch (URISyntaxException e) {
                errors.add("Invalid URI format: " + dto.getUri());
                dto.setUri(null);
                model = dto.newModel();
            }
            errors.addAll(relationConverter.addRelations(model, dto.getRelations()));
            if (!errors.isEmpty()) {
                conversionErrors.put(model, errors);
            }
            models.add(model);
        }
        return models;
    }

    /**
     * Runs every check without writing, and returns the errors of the conversion and of the checks together.
     */
    private static Response checkResponse(GeneticResourceLogic logic, List<GeneticResourceModel> models, boolean update,
                                          Map<GeneticResourceModel, List<String>> conversionErrors) throws Exception {
        MultipleErrorObjectList<MultipleCreateUpdateErrorObject, GeneticResourceModel> errors = logic.checkBeforeCreateOrUpdate(models, update);
        conversionErrors.forEach((model, messages) -> messages.forEach(message -> errors.addError(model, message)));
        if (errors.hasErrors()) {
            return new MultipleErrorResponse(errors.toDTO()).getResponse();
        }
        return new ObjectUriResponse().getResponse();
    }
}
