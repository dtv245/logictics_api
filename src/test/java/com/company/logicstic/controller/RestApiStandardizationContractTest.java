package com.company.logicstic.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.company.logicstic.common.PaginationValidator;
import com.company.logicstic.common.QuerySortPolicy;
import com.company.logicstic.controller.load.LoadController;
import com.company.logicstic.controller.load.TerminalController;
import com.company.logicstic.controller.trip.TripController;
import com.company.logicstic.dto.ApiError;
import com.company.logicstic.dto.PagedResponse;
import com.company.logicstic.dto.load.CreateLoadRequest;
import com.company.logicstic.dto.load.LoadView;
import com.company.logicstic.dto.terminal.CreateTerminalRequest;
import com.company.logicstic.dto.terminal.TerminalView;
import com.company.logicstic.dto.trip.CreateTripRequest;
import com.company.logicstic.dto.trip.TripView;
import com.company.logicstic.entity.Load;
import com.company.logicstic.entity.Terminal;
import com.company.logicstic.entity.Trip;
import com.company.logicstic.exception.ApiException;
import com.company.logicstic.exception.GlobalExceptionHandler;
import com.company.logicstic.service.load.LoadCreationService;
import com.company.logicstic.service.load.LoadService;
import com.company.logicstic.service.load.TerminalService;
import com.company.logicstic.service.rating.LoadPricingGuard;
import com.company.logicstic.service.trip.TripService;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

@ExtendWith(MockitoExtension.class)
class RestApiStandardizationContractTest {

    private static final UUID ID = UUID.fromString("9c340330-52f8-4cc5-bf73-64f346c2d20c");

    @Mock
    private LoadService loadService;

    @Mock
    private LoadCreationService loadCreation;

    @Mock
    private TripService tripService;

    @Mock
    private TerminalService terminalService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(
                        new LoadController(loadService, mock(LoadPricingGuard.class), loadCreation),
                        new TripController(tripService),
                        new TerminalController(terminalService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void createEndpointsKeep201AndExistingBodyWithoutChangingHeaders() throws Exception {
        Load load = new Load();
        load.setId(ID);
        when(loadCreation.create(any(CreateLoadRequest.class), any())).thenReturn(LoadView.from(load));

        Trip trip = new Trip();
        trip.setId(ID);
        when(tripService.create(any(CreateTripRequest.class))).thenReturn(TripView.from(trip));

        Terminal terminal = new Terminal();
        terminal.setId(ID);
        when(terminalService.create(any(CreateTerminalRequest.class))).thenReturn(TerminalView.from(terminal));

        mockMvc.perform(post("/api/loads?clientHint=ignored")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(LOAD_JSON))
                .andExpect(status().isCreated())
                .andExpect(header().doesNotExist("Location"))
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.id").value(ID.toString()));

        mockMvc.perform(post("/api/trips")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Trip 1","totalDistance":10.0,"status":"PLANNED"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(header().doesNotExist("Location"))
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.id").value(ID.toString()));

        mockMvc.perform(post("/api/terminals")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"West Terminal","code":"WST01","countryCode":"US","type":"YARD",
                                 "addressCity":"Reno","addressCountry":"US","addressLine1":"1 Depot Road",
                                 "addressState":"NV","addressZipCode":"89501"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(header().doesNotExist("Location"))
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.id").value(ID.toString()));
    }

    @Test
    void collectionResponsesKeepTheExistingPagedDataShape() throws Exception {
        PagedResponse<LoadView> emptyLoads = new PagedResponse<>(List.of(), 0, 0, 1, 20, false);
        PagedResponse<TripView> emptyTrips = new PagedResponse<>(List.of(), 0, 0, 1, 20, false);
        PagedResponse<TerminalView> emptyTerminals = new PagedResponse<>(List.of(), 0, 0, 1, 20, false);
        when(loadService.search(null, null, null, null, null, 1, 20, "createdAt", true))
                .thenReturn(emptyLoads);
        when(tripService.search(null, null, null, null, 1, 20, "createdAt", true))
                .thenReturn(emptyTrips);
        when(terminalService.search(null, null, null, 1, 20, "createdAt", true)).thenReturn(emptyTerminals);

        for (String path : List.of("/api/loads", "/api/trips", "/api/terminals")) {
            mockMvc.perform(get(path))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.success").value(true))
                    .andExpect(jsonPath("$.data.items").isArray())
                    .andExpect(jsonPath("$.data.currentPage").value(1))
                    .andExpect(jsonPath("$.data.pageSize").value(20))
                    .andExpect(jsonPath("$.meta.pagination").doesNotExist());
        }
    }

    @Test
    void supportedSortsAndDirectionMapToWhitelistedFields() {
        assertThat(QuerySortPolicy.sort("loads", "name", true)
                        .getOrderFor("name")
                        .getDirection())
                .isEqualTo(Sort.Direction.DESC);
        assertThat(QuerySortPolicy.sort("trips", "totalDistance", false)
                        .getOrderFor("totalDistance")
                        .getDirection())
                .isEqualTo(Sort.Direction.ASC);
        assertThat(QuerySortPolicy.sort("terminals", "countryCode", false).getOrderFor("countryCode"))
                .isNotNull();

        var stablePage = PaginationValidator.pageRequest(1, 1000, QuerySortPolicy.sort("loads", "name", false));
        assertThat(stablePage.getPageNumber()).isZero();
        assertThat(stablePage.getPageSize()).isEqualTo(100);
        assertThat(stablePage.getSort().getOrderFor("id")).isNotNull();
        assertThat(PaginationValidator.pageRequest(1, 20, QuerySortPolicy.sort("loads", "name", false))
                        .getSort()
                        .getOrderFor("id")
                        .getDirection())
                .isEqualTo(Sort.Direction.ASC);
    }

    @Test
    void documentedLoadSortExampleUsesSupportedFieldAndDirection() throws Exception {
        when(loadService.search(null, null, null, null, null, 1, 20, "name", true))
                .thenReturn(new PagedResponse<>(List.of(), 0, 0, 1, 20, false));

        mockMvc.perform(get("/api/loads").param("orderBy", "name").param("descending", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items").isArray());

        verify(loadService).search(null, null, null, null, null, 1, 20, "name", true);
    }

    @Test
    void pagedDataKeepsItsExistingFieldsWithoutNewMetadata() throws Exception {
        when(loadService.search(null, null, null, null, null, 2, 20, "createdAt", true))
                .thenReturn(new PagedResponse<>(List.of(), 45, 3, 2, 20, true));
        when(loadService.search(null, null, null, null, null, 3, 20, "createdAt", true))
                .thenReturn(new PagedResponse<>(List.of(), 45, 3, 3, 20, false));
        when(loadService.search(null, null, null, null, null, 4, 20, "createdAt", true))
                .thenReturn(new PagedResponse<>(List.of(), 45, 3, 4, 20, false));

        mockMvc.perform(get("/api/loads").param("page", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.currentPage").value(2))
                .andExpect(jsonPath("$.data.totalItems").value(45))
                .andExpect(jsonPath("$.data.hasNext").value(true))
                .andExpect(jsonPath("$.meta.pagination").doesNotExist());

        mockMvc.perform(get("/api/loads").param("page", "3"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.currentPage").value(3))
                .andExpect(jsonPath("$.data.hasNext").value(false))
                .andExpect(jsonPath("$.meta.pagination").doesNotExist());

        mockMvc.perform(get("/api/loads").param("page", "4"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items").isEmpty())
                .andExpect(jsonPath("$.data.currentPage").value(4))
                .andExpect(jsonPath("$.data.totalPages").value(3))
                .andExpect(jsonPath("$.data.hasNext").value(false))
                .andExpect(jsonPath("$.meta.pagination").doesNotExist());
    }

    @Test
    void unsupportedSortFieldsAreRejectedAndInvalidBooleanDirectionIs400() throws Exception {
        for (String resource : List.of("loads", "trips", "terminals")) {
            ApiException exception =
                    assertThrows(ApiException.class, () -> QuerySortPolicy.sort(resource, "createdDate", true));
            assertThat(exception.getStatus().value()).isEqualTo(400);
            assertThat(exception.getCode()).isEqualTo("INVALID_SORT_FIELD");
        }
        assertThrows(ApiException.class, () -> QuerySortPolicy.sort("loads", "name,status", false));
        assertThrows(ApiException.class, () -> QuerySortPolicy.sort("loads", "name;DROP TABLE loads", false));

        for (String invalidSort : List.of("createdDate", "name;DROP TABLE loads")) {
            when(loadService.search(null, null, null, null, null, 1, 20, invalidSort, true))
                    .thenThrow(new ApiException(
                            HttpStatus.BAD_REQUEST,
                            "INVALID_SORT_FIELD",
                            "Sort field is not supported",
                            List.of(new ApiError("orderBy", "INVALID_SORT_FIELD", "Choose a supported sort field")),
                            Map.of()));
            mockMvc.perform(get("/api/loads").param("orderBy", invalidSort))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("INVALID_SORT_FIELD"))
                    .andExpect(jsonPath("$.errors[0].field").value("orderBy"));
        }

        mockMvc.perform(get("/api/trips").param("descending", "sideways")).andExpect(status().isBadRequest());
    }

    @Test
    void tripsCollectionPassesTheLoadIdFilterToTheService() throws Exception {
        UUID loadId = UUID.randomUUID();
        when(tripService.search(null, null, null, loadId, 1, 20, "createdAt", true))
                .thenReturn(new PagedResponse<>(List.of(), 0, 0, 1, 20, false));

        mockMvc.perform(get("/api/trips").param("loadId", loadId.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items").isArray());

        verify(tripService).search(null, null, null, loadId, 1, 20, "createdAt", true);
    }

    private static final String LOAD_JSON = """
            {
              "name":"Load 1","type":"GENERAL","status":"PLANNED","distance":10.0,
              "isInProximity":false,"customerId":"00000000-0000-0000-0000-000000000001","source":"MANUAL",
              "isHazmat":false,"deliveryCostAmount":0.00,"deliveryCostCurrency":"USD",
              "originAddressLine1":"1 Origin Road","originAddressCity":"Reno","originAddressState":"NV",
              "originAddressZipCode":"89501","originAddressCountry":"US",
              "originLocationLatitude":39.5296,"originLocationLongitude":-119.8138,
              "destinationAddressLine1":"2 Destination Road","destinationAddressCity":"Sacramento",
              "destinationAddressState":"CA","destinationAddressZipCode":"95814","destinationAddressCountry":"US",
              "destinationLocationLatitude":38.5816,"destinationLocationLongitude":-121.4944
            }
            """;
}
