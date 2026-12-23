package com.backbase.stream.service;

import static com.backbase.accesscontrol.assignpermissions.api.integration.v1.model.BatchResponseItemExtended.StatusEnum.HTTP_STATUS_BAD_REQUEST;
import static com.backbase.accesscontrol.assignpermissions.api.integration.v1.model.BatchResponseItemExtended.StatusEnum.HTTP_STATUS_INTERNAL_SERVER_ERROR;
import static com.backbase.accesscontrol.assignpermissions.api.integration.v1.model.BatchResponseItemExtended.StatusEnum.HTTP_STATUS_OK;
import static com.backbase.stream.LambdaAssertions.assertEqualsTo;
import static com.backbase.stream.WebClientTestUtils.buildWebResponseExceptionMono;
import static com.backbase.stream.legalentity.model.LegalEntityStatus.ENABLED;
import static java.util.Arrays.asList;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.http.HttpStatus.BAD_REQUEST;

import com.backbase.accesscontrol.assignpermissions.api.integration.v1.model.AssignUserPermissionsBatch;
import com.backbase.accesscontrol.assignpermissions.api.integration.v1.model.DataGroupNameIdentifier;
import com.backbase.accesscontrol.assignpermissions.api.service.v1.AssignPermissionsApi;
import com.backbase.accesscontrol.assignpermissions.api.service.v1.model.UserPermissionItem;
import com.backbase.accesscontrol.assignpermissions.api.service.v1.model.UserPermissions;
import com.backbase.accesscontrol.datagroup.api.integration.v1.model.BatchResponseItemExtended.StatusEnum;
import com.backbase.accesscontrol.datagroup.api.integration.v1.model.DataItemBatchUpdate;
import com.backbase.accesscontrol.datagroup.api.service.v1.DataGroupApi;
import com.backbase.accesscontrol.datagroup.api.service.v1.model.DataGroup;
import com.backbase.accesscontrol.datagroup.api.service.v1.model.DataGroupCreateRequest;
import com.backbase.accesscontrol.datagroup.api.service.v1.model.DataGroupUpdateRequest;
import com.backbase.accesscontrol.datagroup.api.service.v1.model.GetDataGroups;
import com.backbase.accesscontrol.functiongroup.api.integration.v1.model.FunctionGroupNameIdentifier;
import com.backbase.accesscontrol.functiongroup.api.service.v1.FunctionGroupApi;
import com.backbase.accesscontrol.functiongroup.api.service.v1.model.FunctionGroupItem;
import com.backbase.accesscontrol.functiongroup.api.service.v1.model.FunctionGroupItem.TypeEnum;
import com.backbase.accesscontrol.functiongroup.api.service.v1.model.GetFunctionGroups;
import com.backbase.accesscontrol.permissioncheck.api.service.v1.PermissionCheckApi;
import com.backbase.accesscontrol.permissioncheck.api.service.v1.model.DataItem;
import com.backbase.accesscontrol.permissioncheck.api.service.v1.model.UserDataItemPermission;
import com.backbase.accesscontrol.permissioncheck.api.service.v1.model.UserDataItemPermissionsList;
import com.backbase.accesscontrol.serviceagreement.api.integration.v1.model.Action;
import com.backbase.accesscontrol.serviceagreement.api.integration.v1.model.BatchResponseItemExtended;
import com.backbase.accesscontrol.serviceagreement.api.integration.v1.model.ParticipantCreateRequest;
import com.backbase.accesscontrol.serviceagreement.api.integration.v1.model.ResultId;
import com.backbase.accesscontrol.serviceagreement.api.integration.v1.model.ServiceAgreementAdmin;
import com.backbase.accesscontrol.serviceagreement.api.integration.v1.model.ServiceAgreementAdminsBatchUpdateRequest;
import com.backbase.accesscontrol.serviceagreement.api.integration.v1.model.ServiceAgreementCreateRequest;
import com.backbase.accesscontrol.serviceagreement.api.integration.v1.model.ServiceAgreementDetails;
import com.backbase.accesscontrol.serviceagreement.api.integration.v1.model.ServiceAgreementUserExternal;
import com.backbase.accesscontrol.serviceagreement.api.integration.v1.model.ServiceAgreementUsersBatchUpdateRequest;
import com.backbase.accesscontrol.serviceagreement.api.integration.v1.model.Status;
import com.backbase.accesscontrol.serviceagreement.api.integration.v1.model.StatusCode;
import com.backbase.accesscontrol.serviceagreement.api.integration.v1.model.UpdateParticipantItem;
import com.backbase.accesscontrol.serviceagreement.api.service.v1.ServiceAgreementApi;
import com.backbase.accesscontrol.serviceagreement.api.service.v1.model.Participant;
import com.backbase.accesscontrol.serviceagreement.api.service.v1.model.ServiceAgreementParticipants;
import com.backbase.accesscontrol.serviceagreement.api.service.v1.model.ServiceAgreementUpdateRequest;
import com.backbase.accesscontrol.serviceagreement.api.service.v1.model.ServiceAgreementUsers;
import com.backbase.accesscontrol.usercontext.api.service.v1.UserContextApi;
import com.backbase.accesscontrol.usercontext.api.service.v1.model.ContextServiceAgreement;
import com.backbase.accesscontrol.usercontext.api.service.v1.model.GetContexts;
import com.backbase.dbs.arrangement.api.service.v3.ArrangementsApi;
import com.backbase.dbs.arrangement.api.service.v3.model.ArrangementItem;
import com.backbase.dbs.arrangement.api.service.v3.model.ArrangementSearchesListResponse;
import com.backbase.dbs.arrangement.api.service.v3.model.ArrangementsSearchesPostRequest;
import com.backbase.dbs.user.api.service.v2.UserManagementApi;
import com.backbase.stream.configuration.AccessControlConfigurationProperties;
import com.backbase.stream.configuration.DeletionProperties;
import com.backbase.stream.legalentity.model.AssignedPermission;
import com.backbase.stream.legalentity.model.BaseProductGroup;
import com.backbase.stream.legalentity.model.BaseProductGroup.ProductGroupTypeEnum;
import com.backbase.stream.legalentity.model.BatchProductGroup;
import com.backbase.stream.legalentity.model.BusinessFunctionGroup;
import com.backbase.stream.legalentity.model.CurrentAccount;
import com.backbase.stream.legalentity.model.CustomDataGroupItem;
import com.backbase.stream.legalentity.model.JobProfileUser;
import com.backbase.stream.legalentity.model.LegalEntity;
import com.backbase.stream.legalentity.model.LegalEntityParticipant;
import com.backbase.stream.legalentity.model.LegalEntityType;
import com.backbase.stream.legalentity.model.ProductGroup;
import com.backbase.stream.legalentity.model.SavingsAccount;
import com.backbase.stream.legalentity.model.ServiceAgreement;
import com.backbase.stream.legalentity.model.ServiceAgreementUserAction;
import com.backbase.stream.legalentity.model.User;
import com.backbase.stream.product.task.BatchProductGroupTask;
import com.backbase.stream.product.task.BatchProductIngestionMode;
import com.backbase.stream.product.task.ProductGroupTask;
import com.backbase.stream.utils.BatchResponseUtils;
import com.backbase.stream.worker.exception.StreamTaskException;
import com.backbase.stream.worker.model.TaskHistory;
import com.backbase.stream.worker.model.StreamTask;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.AllArgsConstructor;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

@ExtendWith(MockitoExtension.class)
class AccessGroupServiceTest {

    @InjectMocks
    private AccessGroupService subject;
    @Mock
    private UserManagementApi usersApi;
    @Mock
    ArrangementsApi arrangementsApi;
    @Mock
    private PermissionCheckApi permissionCheckServiceApi;
    @Mock
    private DataGroupApi dataGroupServiceApi;
    @Mock
    private com.backbase.accesscontrol.datagroup.api.integration.v1.DataGroupApi dataGroupIntegrationApi;
    @Mock
    private FunctionGroupApi functionGroupServiceApi;
    @Mock
    private com.backbase.accesscontrol.functiongroup.api.integration.v1.FunctionGroupApi functionGroupIntegrationApi;
    @Mock
    private ServiceAgreementApi serviceAgreementServiceApi;
    @Mock
    private com.backbase.accesscontrol.serviceagreement.api.integration.v1.ServiceAgreementApi serviceAgreementIntegrationApi;
    @Mock
    private AssignPermissionsApi assignPermissionsServiceApi;
    @Mock
    private com.backbase.accesscontrol.assignpermissions.api.integration.v1.AssignPermissionsApi assignPermissionsIntegrationApi;
    @Mock
    private UserContextApi userContextApi;
    @Spy
    private DeletionProperties configurationProperties;
    @Spy
    private BatchResponseUtils batchResponseUtils;
    @Mock
    private AccessControlConfigurationProperties accessControlProperties;
    @Captor
    private ArgumentCaptor<List<DataItemBatchUpdate>> presentationDataGroupItemPutRequestBodyCaptor;

    String userInternalId = "userInternalId";
    private static final OffsetDateTime VALID_FROM = OffsetDateTime.of(LocalDateTime.now().minusYears(1L),
        ZoneOffset.UTC);
    private static final OffsetDateTime VALID_UNTIL = OffsetDateTime.of(LocalDateTime.now().plusMonths(10L),
        ZoneOffset.UTC);

    @Test
    void shouldCreateServiceAgreement() {
        String saExId = "someSaExId";
        String saName = "someSaName";
        String saDesc = "someSaDesc";
        String participantExId = "someParticipantExId";
        String saInId = "someSaInId";

        StreamTask streamTask = Mockito.mock(StreamTask.class);
        ServiceAgreement serviceAgreement = new ServiceAgreement()
            .externalId(saExId).name(saName).description(saDesc)
            .validFrom(VALID_FROM).validUntil(VALID_UNTIL)
            .participants(List.of(new LegalEntityParticipant().externalId(participantExId)));

        when(serviceAgreementIntegrationApi.ingestServiceAgreement(any())).thenReturn(
            Mono.just(new ResultId().id(saInId)));

        ServiceAgreement actual = subject.createServiceAgreement(streamTask, serviceAgreement).block();

        assertEquals(saInId, actual.getInternalId());

        ServiceAgreementCreateRequest expectedSA = new ServiceAgreementCreateRequest()
            .status(Status.ENABLED).isSingle(null)
            .validFrom(VALID_FROM).validUntil(VALID_UNTIL)
            .externalId(saExId).name(saName).description(saDesc)
            .participants(List.of(new ParticipantCreateRequest().externalId(participantExId)));
        verify(serviceAgreementIntegrationApi).ingestServiceAgreement(expectedSA);
    }

    @Test
    void shouldHandleErrorOnCreateServiceAgreement() {
        String saExId = "someSaExId";
        String saName = "someSaName";
        String saDesc = "someSaDesc";
        String participantExId = "someParticipantExId";

        StreamTask streamTask = Mockito.mock(StreamTask.class);
        ServiceAgreement serviceAgreement = new ServiceAgreement()
            .externalId(saExId).name(saName).description(saDesc)
            .participants(List.of(new LegalEntityParticipant().externalId(participantExId)));

        String errorMessage = "some error";
        WebClientResponseException.InternalServerError error =
            Mockito.mock(WebClientResponseException.InternalServerError.class);
        when(error.getResponseBodyAsString()).thenReturn(errorMessage);
        when(serviceAgreementIntegrationApi.ingestServiceAgreement(any()))
            .thenReturn(Mono.error(error));

        assertThrows(StreamTaskException.class,
            () -> subject.createServiceAgreement(streamTask, serviceAgreement).block());

        verify(streamTask).error("service-agreement", "create", "failed", saExId, "", error, errorMessage,
            "Failed to create Service Agreement");
    }

    @Test
    void shouldSetupProductGroupThatAlreadyExists() {
        String saInId = "someSaInId";
        String saExId = "someSaExId";
        String existingDgItemExId1 = "someDgItemExId1";
        String existingDgItemInId1 = existingDgItemExId1 + "in";
        String productGroupName = "somePgName";

        ProductGroupTask streamTask = new ProductGroupTask().data(new ProductGroup()
            .serviceAgreement(new ServiceAgreement().externalId(saExId).internalId(saInId))
            .productGroupType(ProductGroupTypeEnum.CUSTOM)
            .name(productGroupName)
            .customDataGroupItems(List.of(
                new CustomDataGroupItem().internalId(existingDgItemInId1).externalId(existingDgItemExId1))));

        when(dataGroupServiceApi.getDataGroups(saInId, ProductGroupTypeEnum.CUSTOM.name(), true, null, 1000))
            .thenReturn(Mono.just(new GetDataGroups().dataGroups(
                List.of(new DataGroup().id(existingDgItemInId1).name(productGroupName)))));

        when(dataGroupServiceApi.updateDataGroup(any(), any())).thenReturn(Mono.empty());

        subject.setupProductGroups(streamTask).block();

        DataGroupUpdateRequest expectedDGUpdate1 = new DataGroupUpdateRequest();
        expectedDGUpdate1.setDataItems(Set.of(existingDgItemInId1));
        expectedDGUpdate1.setName(productGroupName);

        verify(dataGroupServiceApi).updateDataGroup(existingDgItemInId1, expectedDGUpdate1);
    }

    @Test
    void shouldSetAdministrators() {
        String leName = "someLeName";
        String leInId = "someLeInId";
        String saExId = "someSaExId";
        String fullName = "John Smith";
        String userExId = "someUserExId";

        LegalEntity legalEntity =
            new LegalEntity(leName, LegalEntityType.CUSTOMER, List.of(
                new User().fullName(fullName).legalEntityId(leInId).externalId(userExId)))
                .masterServiceAgreement(new ServiceAgreement().externalId(saExId));

        when(serviceAgreementIntegrationApi.batchUpdateServiceAgreementAdmins(any()))
            .thenReturn(Flux.just(new BatchResponseItemExtended()));

        subject.setAdministrators(legalEntity).block();

        ServiceAgreementAdminsBatchUpdateRequest expected = new ServiceAgreementAdminsBatchUpdateRequest()
            .action(Action.ADD).addUsersItem(new ServiceAgreementAdmin()
                .externalServiceAgreementId(saExId).externalUserId(userExId));
        verify(serviceAgreementIntegrationApi).batchUpdateServiceAgreementAdmins(expected);
    }

    @Test
    void getServiceAgreementByExternalIdRetrievesServiceAgreementByExternalId() {
        final String externalId = "someExternalId";
        final Mono<ServiceAgreementDetails> dbsSa = Mono.just(new ServiceAgreementDetails().externalId(externalId));

        when(serviceAgreementIntegrationApi.getServiceAgreementByExternalId(eq(externalId))).thenReturn(dbsSa);

        Mono<ServiceAgreement> result = subject.getServiceAgreementByExternalId(externalId);

        ServiceAgreement expected = new ServiceAgreement().externalId(externalId);

        StepVerifier.create(result)
            .assertNext(serviceAgreement -> assertEquals(serviceAgreement, expected))
            .verifyComplete();
    }

    @Test
    void getServiceAgreementByExternalIdReturnsEmptyOnServiceAgreementNotFound() {
        final String externalId = "someExternalId";

        Mono<ServiceAgreementDetails> response =
            buildWebResponseExceptionMono(WebClientResponseException.NotFound.class, HttpMethod.GET);
        when(serviceAgreementIntegrationApi.getServiceAgreementByExternalId(eq(externalId)))
            .thenReturn(response);

        Mono<ServiceAgreement> actual = subject.getServiceAgreementByExternalId(externalId);

        actual.subscribe(assertEqualsTo(null));
    }

    @Test
    void updateServiceAgreement() {
        final String saInternalId = "someSaInternalId";
        final String saExternalId = "someSaExternalId";
        final String description = "someDescription";
        final String name = "someName";
        final List<ServiceAgreementUserAction> regularUsers = asList("userId1", "userId2").stream()
            .map(u -> new ServiceAgreementUserAction().userProfile(new JobProfileUser().user(new User()
                    .externalId("ex_" + u).internalId("in_" + u)))
                .action(ServiceAgreementUserAction.ActionEnum.ADD))
            .collect(Collectors.toList());

        StreamTask streamTask = Mockito.mock(StreamTask.class);

        ServiceAgreement serviceAgreement = buildInputServiceAgreement(saInternalId, saExternalId, description, name);

        serviceAgreement
            .addParticipantsItem(new LegalEntityParticipant().externalId("p1").sharingAccounts(true)
                .sharingUsers(true).action(LegalEntityParticipant.ActionEnum.ADD))
            .addParticipantsItem(new LegalEntityParticipant().externalId("p2").sharingAccounts(false)
                .sharingUsers(false).action(LegalEntityParticipant.ActionEnum.ADD));

        when(serviceAgreementIntegrationApi.batchUpdateParticipants(any()))
            .thenReturn(Flux.concat(
                Mono.just(new BatchResponseItemExtended().action(Action.ADD).resourceId("p1")
                    .status(StatusCode.HTTP_STATUS_OK)),
                Mono.just(new BatchResponseItemExtended().action(Action.ADD).resourceId("p2")
                    .status(StatusCode.HTTP_STATUS_OK))
            ));

        Flux<BatchResponseItemExtended> usersResponse = Flux.fromIterable(regularUsers.stream()
            .map(u -> new BatchResponseItemExtended().status(StatusCode.HTTP_STATUS_OK)
                .resourceId(u.getUserProfile().getUser().getExternalId()))
            .collect(Collectors.toList()));
        when(serviceAgreementIntegrationApi.batchUpdateServiceAgreementUsers(any())).thenReturn(usersResponse);

        when(serviceAgreementServiceApi.getServiceAgreementParticipants(eq(saInternalId)))
            .thenReturn(Mono.just(new ServiceAgreementParticipants()));

        Mono<ServiceAgreementUsers> emptyExistingUsersList = Mono.just(new ServiceAgreementUsers());
        when(serviceAgreementServiceApi.getServiceAgreementUsers(saInternalId, null, 1000)).thenReturn(
            emptyExistingUsersList);

        Mono<ServiceAgreement> result = subject.updateServiceAgreementAssociations(streamTask, serviceAgreement,
            regularUsers);
        result.block();

        InOrder inOrderValidator = inOrder(serviceAgreementIntegrationApi);
        thenUpdateParticipantsCall(inOrderValidator, saExternalId, Action.ADD,
            new ExpectedParticipantUpdate("p1", true, true),
            new ExpectedParticipantUpdate("p2", false, false));

        thenRegularUsersUpdateCall(saExternalId, Action.ADD, "ex_userId1", "ex_userId2");
    }

    @Test
    void updateServiceAgreementWithExistingParticipants() {
        final String saInternalId = "someSaInternalId";
        final String saExternalId = "someSaExternalId";
        final String description = "someDescription";
        final String name = "someName";
        final List<ServiceAgreementUserAction> regularUsersToAdd = asList("userId1", "userId2").stream()
            .map(u -> new ServiceAgreementUserAction().userProfile(new JobProfileUser().user(new User()
                    .externalId("ex_" + u).internalId("in_" + u)))
                .action(ServiceAgreementUserAction.ActionEnum.ADD))
            .toList();
        final List<ServiceAgreementUserAction> regularUsersToRemove = asList("userId3", "userId4").stream()
            .map(u -> new ServiceAgreementUserAction().userProfile(new JobProfileUser().user(new User()
                    .externalId("ex_" + u).internalId("in_" + u)))
                .action(ServiceAgreementUserAction.ActionEnum.REMOVE))
            .toList();
        final List<ServiceAgreementUserAction> regularUsers =
            Stream.concat(regularUsersToAdd.stream(), regularUsersToRemove.stream()).collect(Collectors.toList());

        StreamTask streamTask = Mockito.mock(StreamTask.class);

        ServiceAgreement serviceAgreement = buildInputServiceAgreement(saInternalId, saExternalId, description, name);

        // participants
        serviceAgreement
            .addParticipantsItem(new LegalEntityParticipant().externalId("p1").sharingAccounts(true)
                .sharingUsers(true).action(LegalEntityParticipant.ActionEnum.ADD))
            .addParticipantsItem(new LegalEntityParticipant().externalId("p2").sharingAccounts(false)
                .sharingUsers(false).action(LegalEntityParticipant.ActionEnum.REMOVE))
            .addParticipantsItem(new LegalEntityParticipant().externalId("p3").sharingAccounts(false)
                .sharingUsers(false).action(LegalEntityParticipant.ActionEnum.ADD));

        when(serviceAgreementIntegrationApi.batchUpdateParticipants(any()))
            .thenReturn(Flux.concat(Mono.just(new BatchResponseItemExtended().status(StatusCode.HTTP_STATUS_OK))));

        when(serviceAgreementServiceApi.getServiceAgreementParticipants(eq(saInternalId)))
            .thenReturn(Mono.just(new ServiceAgreementParticipants().participants(List.of(
                new Participant().externalId("p1"),
                new Participant().externalId("p2")
            ))));

        // users
        Flux<BatchResponseItemExtended> usersResponse = Flux.fromIterable(regularUsers.stream()
            .map(u -> new BatchResponseItemExtended().status(StatusCode.HTTP_STATUS_OK)
                .resourceId(u.getUserProfile().getUser().getExternalId()))
            .collect(Collectors.toList()));
        when(serviceAgreementIntegrationApi.batchUpdateServiceAgreementUsers(any())).thenReturn(usersResponse);

        Mono<ServiceAgreementUsers> existingUsersList =
            Mono.just(new ServiceAgreementUsers().userIds(List.of(
                new com.backbase.accesscontrol.serviceagreement.api.service.v1.model.User().userId("in_userId1"),
                new com.backbase.accesscontrol.serviceagreement.api.service.v1.model.User().userId("in_userId3"))));
        when(serviceAgreementServiceApi.getServiceAgreementUsers(saInternalId, null, 1000))
            .thenReturn(existingUsersList);

        Mono<ServiceAgreement> result = subject.updateServiceAgreementAssociations(streamTask, serviceAgreement,
            regularUsers);
        result.block();

        InOrder inOrderValidator = inOrder(serviceAgreementIntegrationApi);
        thenUpdateParticipantsCall(inOrderValidator, saExternalId, Action.ADD,
            new ExpectedParticipantUpdate("p3", false, false));
        thenUpdateParticipantsCall(inOrderValidator, saExternalId, Action.REMOVE,
            new ExpectedParticipantUpdate("p2", false, false));

        thenRegularUsersUpdateCall(saExternalId, Action.REMOVE, "ex_userId3");
        thenRegularUsersUpdateCall(saExternalId, Action.ADD, "ex_userId2");
    }

    @Test
    void updateParticipantsLogsAllErrors() {
        final String saExternalId = "someSaExternalId";
        final String saInternalId = "someSaInternalId";

        StreamTask streamTask = Mockito.spy(StreamTask.class);

        ServiceAgreement serviceAgreement = new ServiceAgreement().internalId(saInternalId).externalId(saExternalId);

        serviceAgreement
            .addParticipantsItem(new LegalEntityParticipant().externalId("p1").sharingAccounts(true)
                .sharingUsers(true).action(LegalEntityParticipant.ActionEnum.ADD))
            .addParticipantsItem(new LegalEntityParticipant().externalId("p2").sharingAccounts(false)
                .sharingUsers(false).action(LegalEntityParticipant.ActionEnum.ADD))
            .addParticipantsItem(new LegalEntityParticipant().externalId("p3").sharingAccounts(false)
                .sharingUsers(false).action(LegalEntityParticipant.ActionEnum.ADD))
            .addParticipantsItem(new LegalEntityParticipant().externalId("p4").sharingAccounts(false)
                .sharingUsers(false).action(LegalEntityParticipant.ActionEnum.ADD));

        when(serviceAgreementIntegrationApi.batchUpdateParticipants(any()))
            .thenReturn(Flux.concat(
                Mono.just(new BatchResponseItemExtended().action(Action.ADD).resourceId("p1")
                    .status(StatusCode.HTTP_STATUS_OK)),
                Mono.just(new BatchResponseItemExtended().action(Action.ADD).resourceId("p2")
                    .status(StatusCode.HTTP_STATUS_INTERNAL_SERVER_ERROR)),
                Mono.just(new BatchResponseItemExtended().action(Action.ADD).resourceId("p3")
                    .status(StatusCode.HTTP_STATUS_INTERNAL_SERVER_ERROR)),
                Mono.just(new BatchResponseItemExtended().action(Action.ADD).resourceId("p4")
                    .status(StatusCode.HTTP_STATUS_OK))
            ));

        when(serviceAgreementServiceApi.getServiceAgreementParticipants(eq(saInternalId)))
            .thenReturn(Mono.just(new ServiceAgreementParticipants()));

        Mono<Map<LegalEntityParticipant.ActionEnum, Mono<ServiceAgreement>>> result =
            subject.updateParticipants(streamTask, serviceAgreement);
        assertThrows(StreamTaskException.class, () -> {
            Map<LegalEntityParticipant.ActionEnum, Mono<ServiceAgreement>> map = result.block();
            map.get(LegalEntityParticipant.ActionEnum.ADD)
                .then(map.get(LegalEntityParticipant.ActionEnum.REMOVE))
                .block();
        });

        InOrder verifier = inOrder(streamTask);
        verifier.verify(streamTask).error(eq("participant"), eq("update-participant"), eq("failed"),
            eq("p2"), eq(null), any(String.class), any(String.class), any(String.class));
        verifier.verify(streamTask).error(eq("participant"), eq("update-participant"), eq("failed"),
            eq("p3"), eq(null), any(String.class), any(String.class), any(String.class));
    }

    @Test
    void assignPermissionsBatchDropsCombinationDuplicatedByMerge() {
        BatchProductGroupTask task = mergeTask();
        Map<BusinessFunctionGroup, List<BaseProductGroup>> requested = new HashMap<>();
        requested.put(new BusinessFunctionGroup().id("fg-1").name("fg-name-1").serviceAgreementId("sa-internal-id"),
            List.of(new BaseProductGroup().internalId("dg-1").name("dg-name-1"),
                new BaseProductGroup().internalId("dg-2").name("dg-name-2"),
                new BaseProductGroup().internalId("dg-3").name("dg-name-3")));

        when(functionGroupServiceApi.getFunctionGroups("sa-internal-id"))
            .thenReturn(Mono.just(new GetFunctionGroups().functionGroups(List.of())));
        when(assignPermissionsServiceApi.getUserPermissions("user-internal-id", "sa-internal-id"))
            .thenReturn(Mono.just(new UserPermissions().permissions(List.of(
                new UserPermissionItem().functionGroupId("fg-1").dataGroupIds(Set.of("dg-1", "dg-2")),
                new UserPermissionItem().functionGroupId("fg-1").dataGroupIds(Set.of("dg-1", "dg-2", "dg-3")),
                new UserPermissionItem().functionGroupId("fg-1").dataGroupIds(Set.of("dg-1", "dg-2")),
                new UserPermissionItem().functionGroupId("fg-2").dataGroupIds(Set.of())))));
        when(functionGroupServiceApi.bulkSearchFunctionGroups(any()))
            .thenReturn(Mono.just(new GetFunctionGroups().functionGroups(List.of(
                new FunctionGroupItem().id("fg-1").name("fg-name-1").serviceAgreementId("sa-internal-id"),
                new FunctionGroupItem().id("fg-2").name("fg-name-2").serviceAgreementId("sa-internal-id")))));
        when(dataGroupServiceApi.bulkSearchDataGroups(any()))
            .thenReturn(Mono.just(new GetDataGroups().dataGroups(List.of(
                new DataGroup().id("dg-1").name("dg-name-1").type("ARRANGEMENTS"),
                new DataGroup().id("dg-2").name("dg-name-2").type("ARRANGEMENTS"),
                new DataGroup().id("dg-3").name("dg-name-3").type("ARRANGEMENTS")))));
        when(assignPermissionsIntegrationApi.batchUpdateUserPermissions(any())).thenReturn(Flux.empty());

        subject.assignPermissionsBatch(task, Map.of(mergeUser(), requested)).block();

        assertPermissions(
            "fg-name-1=[dg-name-1, dg-name-2]",
            "fg-name-1=[dg-name-1, dg-name-2, dg-name-3]",
            "fg-name-2=[]");
    }

    @Test
    void assignPermissionsBatchKeepsDistinctCombinationsOfFunctionGroup() {
        BatchProductGroupTask task = mergeTask();
        Map<BusinessFunctionGroup, List<BaseProductGroup>> requested = new HashMap<>();
        requested.put(new BusinessFunctionGroup().id("fg-1").name("fg-name-1").serviceAgreementId("sa-internal-id"),
            List.of(new BaseProductGroup().internalId("arr-3").name("arr-name-3")));

        when(functionGroupServiceApi.getFunctionGroups("sa-internal-id"))
            .thenReturn(Mono.just(new GetFunctionGroups().functionGroups(List.of())));
        when(assignPermissionsServiceApi.getUserPermissions("user-internal-id", "sa-internal-id"))
            .thenReturn(Mono.just(new UserPermissions().permissions(List.of(
                new UserPermissionItem().functionGroupId("fg-1").dataGroupIds(Set.of("arr-1", "cust-1")),
                new UserPermissionItem().functionGroupId("fg-1").dataGroupIds(Set.of("arr-2", "cust-2"))))));
        when(functionGroupServiceApi.bulkSearchFunctionGroups(any()))
            .thenReturn(Mono.just(new GetFunctionGroups().functionGroups(List.of(
                new FunctionGroupItem().id("fg-1").name("fg-name-1").serviceAgreementId("sa-internal-id")))));
        when(dataGroupServiceApi.bulkSearchDataGroups(any()))
            .thenReturn(Mono.just(new GetDataGroups().dataGroups(List.of(
                new DataGroup().id("arr-1").name("arr-name-1").type("ARRANGEMENTS"),
                new DataGroup().id("arr-2").name("arr-name-2").type("ARRANGEMENTS"),
                new DataGroup().id("cust-1").name("cust-name-1").type("CUSTOMERS"),
                new DataGroup().id("cust-2").name("cust-name-2").type("CUSTOMERS")))));
        when(assignPermissionsIntegrationApi.batchUpdateUserPermissions(any())).thenReturn(Flux.empty());

        subject.assignPermissionsBatch(task, Map.of(mergeUser(), requested)).block();

        assertPermissions(
            "fg-name-1=[arr-name-1, arr-name-3, cust-name-1]",
            "fg-name-1=[arr-name-2, cust-name-2]");
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void assignPermissionsBatchRemovesDuplicatesFromRequest(boolean replace) {
        BatchProductGroupTask task = mergeTask();
        if (replace) {
            task.setIngestionMode(BatchProductIngestionMode.REPLACE);
        } else {
            stubNoExistingPermissions();
        }
        BaseProductGroup dg1 = new BaseProductGroup().internalId("dg-1").name("dg-name-1");
        BaseProductGroup dg2 = new BaseProductGroup().internalId("dg-2").name("dg-name-2");
        Map<BusinessFunctionGroup, List<BaseProductGroup>> requested = new HashMap<>();
        requested.put(requestedFunctionGroup("first"), List.of(dg1, dg2, dg1));
        requested.put(requestedFunctionGroup("second"), List.of(dg2, dg1));
        requested.put(requestedFunctionGroup("third"), List.of());
        when(assignPermissionsIntegrationApi.batchUpdateUserPermissions(any())).thenReturn(Flux.empty());

        subject.assignPermissionsBatch(task, Map.of(mergeUser(), requested)).block();

        assertPermissions("fg-name-1=[dg-name-1, dg-name-2]");
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void assignPermissionsBatchKeepsDistinctCombinationsFromRequest(boolean replace) {
        BatchProductGroupTask task = mergeTask();
        if (replace) {
            task.setIngestionMode(BatchProductIngestionMode.REPLACE);
        } else {
            stubNoExistingPermissions();
        }
        Map<BusinessFunctionGroup, List<BaseProductGroup>> requested = new LinkedHashMap<>();
        requested.put(requestedFunctionGroup("first"),
            List.of(new BaseProductGroup().internalId("arr-1").name("arr-name-1"),
                new BaseProductGroup().internalId("cust-1").name("cust-name-1")
                    .productGroupType(BaseProductGroup.ProductGroupTypeEnum.CUSTOMERS)));
        requested.put(requestedFunctionGroup("second"),
            List.of(new BaseProductGroup().internalId("arr-2").name("arr-name-2"),
                new BaseProductGroup().internalId("cust-2").name("cust-name-2")
                    .productGroupType(BaseProductGroup.ProductGroupTypeEnum.CUSTOMERS)));
        when(assignPermissionsIntegrationApi.batchUpdateUserPermissions(any())).thenReturn(Flux.empty());

        subject.assignPermissionsBatch(task, Map.of(mergeUser(), requested)).block();

        assertPermissions(
            "fg-name-1=[arr-name-1, cust-name-1]",
            "fg-name-1=[arr-name-2, cust-name-2]");
    }

    @Test
    void assignPermissionsBatchKeepsGroupsWithoutInternalIds() {
        BatchProductGroupTask task = mergeTask();
        task.setIngestionMode(BatchProductIngestionMode.REPLACE);
        Map<BusinessFunctionGroup, List<BaseProductGroup>> requested = new LinkedHashMap<>();
        List<BaseProductGroup> dataGroups = List.of(new BaseProductGroup().name("dg-name-1"),
            new BaseProductGroup().name("dg-name-2"));
        requested.put(new BusinessFunctionGroup().name("fg-name-1").serviceAgreementId("sa-internal-id"), dataGroups);
        requested.put(new BusinessFunctionGroup().name("fg-name-2").serviceAgreementId("sa-internal-id"), dataGroups);
        when(assignPermissionsIntegrationApi.batchUpdateUserPermissions(any())).thenReturn(Flux.empty());

        subject.assignPermissionsBatch(task, Map.of(mergeUser(), requested)).block();

        assertPermissions(
            "fg-name-1=[dg-name-1, dg-name-2]",
            "fg-name-2=[dg-name-1, dg-name-2]");
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void assignPermissionsBatchFetchesMissingServiceAgreementId(boolean functionGroupAssigned) {
        BatchProductGroupTask task = mergeTask();
        Map<BusinessFunctionGroup, List<BaseProductGroup>> requested = Map.of(
            new BusinessFunctionGroup().id("fg-1").name("fg-name-1"),
            List.of(new BaseProductGroup().internalId("dg-1").name("dg-name-1")));
        when(functionGroupServiceApi.getFunctionGroups("sa-internal-id"))
            .thenReturn(Mono.just(new GetFunctionGroups().functionGroups(List.of())));
        when(assignPermissionsServiceApi.getUserPermissions("user-internal-id", "sa-internal-id"))
            .thenReturn(Mono.just(new UserPermissions().permissions(functionGroupAssigned
                ? List.of(new UserPermissionItem().functionGroupId("fg-1").dataGroupIds(Set.of()))
                : List.of())));
        when(functionGroupServiceApi.bulkSearchFunctionGroups(any()))
            .thenReturn(Mono.just(new GetFunctionGroups().functionGroups(List.of(
                new FunctionGroupItem().id("fg-1").name("fg-name-1").serviceAgreementId("sa-internal-id")))));
        when(assignPermissionsIntegrationApi.batchUpdateUserPermissions(any())).thenReturn(Flux.empty());

        subject.assignPermissionsBatch(task, Map.of(mergeUser(), requested)).block();

        assertPermissions("fg-name-1=[dg-name-1]");
    }

    private void stubNoExistingPermissions() {
        when(functionGroupServiceApi.getFunctionGroups("sa-internal-id"))
            .thenReturn(Mono.just(new GetFunctionGroups().functionGroups(List.of())));
        when(assignPermissionsServiceApi.getUserPermissions("user-internal-id", "sa-internal-id"))
            .thenReturn(Mono.just(new UserPermissions().permissions(List.of())));
    }

    private static BusinessFunctionGroup requestedFunctionGroup(String description) {
        return new BusinessFunctionGroup().id("fg-1").name("fg-name-1").serviceAgreementId("sa-internal-id")
            .description(description);
    }

    private static BatchProductGroupTask mergeTask() {
        BatchProductGroupTask task = new BatchProductGroupTask().data(new BatchProductGroup().serviceAgreement(
            new ServiceAgreement().externalId("sa-external-id").internalId("sa-internal-id")));
        task.setIngestionMode(BatchProductIngestionMode.UPSERT);
        return task;
    }

    private static User mergeUser() {
        return new User().internalId("user-internal-id").externalId("user-external-id");
    }

    private void assertPermissions(String... expected) {
        ArgumentCaptor<List<AssignUserPermissionsBatch>> captor = ArgumentCaptor.forClass(List.class);
        verify(assignPermissionsIntegrationApi).batchUpdateUserPermissions(captor.capture());
        List<String> actual = captor.getValue().getFirst().getPermissions().stream()
            .map(permission -> permission.getFunctionGroup().getName() + "=" + permission.getDataGroups().stream()
                .map(DataGroupNameIdentifier::getName).sorted().toList())
            .toList();
        assertEquals(List.of(expected), actual);
    }

    @Test
    void assignPermissionsBatch() {
        // Given
        BatchProductGroupTask batchProductGroupTask = new BatchProductGroupTask().data(
            new BatchProductGroup().serviceAgreement(
                new ServiceAgreement().externalId("sa-external-id").internalId("sa-internal-id"))
        );
        batchProductGroupTask.setIngestionMode(BatchProductIngestionMode.UPSERT);

        Map<BusinessFunctionGroup, List<BaseProductGroup>> baseProductGroupMap = new HashMap<>();
        baseProductGroupMap.put(new BusinessFunctionGroup().id("business-function-group-id-1")
                .serviceAgreementId("parent-sa-internal-id"),
            List.of(new BaseProductGroup().internalId("data-group-id-2")));
        baseProductGroupMap.put(new BusinessFunctionGroup().id("business-function-group-id-2")
                .serviceAgreementId("parent-sa-internal-id"),
            List.of(new BaseProductGroup().internalId("data-group-id-3")));
        baseProductGroupMap.put(new BusinessFunctionGroup().id("system-group-id-1")
                .serviceAgreementId("sa-internal-id"),
            List.of(new BaseProductGroup().internalId("data-group-id-4")));

        Map<User, Map<BusinessFunctionGroup, List<BaseProductGroup>>> usersPermissions = new HashMap<>();
        usersPermissions.put(
            new User().internalId("user-internal-id").externalId("user-external-id"),
            baseProductGroupMap
        );

        when(functionGroupServiceApi.getFunctionGroups("sa-internal-id"))
            .thenReturn(Mono.just(new GetFunctionGroups()
                .functionGroups(List.of(
                    new FunctionGroupItem().id("system-group-id-1").type(TypeEnum.SYSTEM),
                    new FunctionGroupItem().id("system-group-id-2").type(TypeEnum.REFERENCE),
                    new FunctionGroupItem().id("system-group-id-3").type(TypeEnum.SYSTEM)
                ))
            ));

        when(assignPermissionsServiceApi.getUserPermissions("user-internal-id", "sa-internal-id"))
            .thenReturn(Mono.just(new UserPermissions().permissions(List.of(
                new UserPermissionItem().functionGroupId("system-group-id-1").dataGroupIds(Set.of()),
                new UserPermissionItem().functionGroupId("system-group-id-2").dataGroupIds(Set.of()),
                new UserPermissionItem().functionGroupId("system-group-id-3").dataGroupIds(Set.of()),
                new UserPermissionItem().functionGroupId("business-function-group-id-1")
                    .dataGroupIds(Set.of("data-group-id-1"))
            ))));

        when(functionGroupServiceApi.bulkSearchFunctionGroups(any()))
            .thenReturn(Mono.just(new GetFunctionGroups().functionGroups(
                List.of(new FunctionGroupItem().id("system-group-id-1").name("system-group-name-1")
                        .serviceAgreementId("sa-internal-id"),
                    new FunctionGroupItem().id("system-group-id-2").name("system-group-name-2")
                        .serviceAgreementId("sa-internal-id"),
                    new FunctionGroupItem().id("business-function-group-id-1")
                        .name("business-function-group-name-1").serviceAgreementId("parent-sa-internal-id"),
                    new FunctionGroupItem().id("business-function-group-id-2")
                        .name("business-function-group-name-2").serviceAgreementId("parent-sa-internal-id")
                )
            )));
        when(serviceAgreementServiceApi.getServiceAgreementById("parent-sa-internal-id"))
            .thenReturn(
                Mono.just(
                    new com.backbase.accesscontrol.serviceagreement.api.service.v1.model.ServiceAgreement()
                        .id("parent-sa-internal-id").externalId("parent-sa-external-id")));
        when(dataGroupServiceApi.bulkSearchDataGroups(any()))
            .thenReturn(Mono.just(new GetDataGroups()
                .dataGroups(List.of(
                        new DataGroup().id("data-group-id-1").name("data-group-name-1").type("data-group-type-1"),
                        new DataGroup().id("data-group-id-2").name("data-group-name-2").type("data-group-type-2"),
                        new DataGroup().id("data-group-id-3").name("data-group-name-3").type("data-group-type-3"),
                        new DataGroup().id("data-group-id-4").name("data-group-name-4").type("data-group-type-4")
                    )
                )
            ));

        when(assignPermissionsIntegrationApi.batchUpdateUserPermissions(any())).thenReturn(Flux.empty());

        // When
        BatchProductGroupTask result = subject.assignPermissionsBatch(batchProductGroupTask, usersPermissions)
            .block();

        // Then
        Assertions.assertSame(batchProductGroupTask, result);

        List<com.backbase.accesscontrol.assignpermissions.api.integration.v1.model.UserPermissionItem> expectedPermissions = List.of(
            new com.backbase.accesscontrol.assignpermissions.api.integration.v1.model.UserPermissionItem()
                .functionGroup(
                    new com.backbase.accesscontrol.assignpermissions.api.integration.v1.model.FunctionGroupNameIdentifier()
                        .name("system-group-name-1").serviceAgreementExternalId("sa-external-id"))
                .dataGroups(List.of(new DataGroupNameIdentifier()
                    .name("data-group-name-4").serviceAgreementExternalId("sa-external-id")
                    .dataGroupType("ARRANGEMENTS"))),
            new com.backbase.accesscontrol.assignpermissions.api.integration.v1.model.UserPermissionItem()
                .functionGroup(
                    new com.backbase.accesscontrol.assignpermissions.api.integration.v1.model.FunctionGroupNameIdentifier()
                        .name("system-group-name-2").serviceAgreementExternalId("sa-external-id")),
            new com.backbase.accesscontrol.assignpermissions.api.integration.v1.model.UserPermissionItem()
                .functionGroup(
                    new com.backbase.accesscontrol.assignpermissions.api.integration.v1.model.FunctionGroupNameIdentifier()
                        .name("business-function-group-name-1")
                        .serviceAgreementExternalId("parent-sa-external-id"))
                .dataGroups(List.of(new DataGroupNameIdentifier()
                        .name("data-group-name-1").serviceAgreementExternalId("sa-external-id")
                        .dataGroupType("data-group-type-1"),
                    new DataGroupNameIdentifier()
                        .name("data-group-name-2").serviceAgreementExternalId("sa-external-id")
                        .dataGroupType("ARRANGEMENTS"))),
            new com.backbase.accesscontrol.assignpermissions.api.integration.v1.model.UserPermissionItem()
                .functionGroup(
                    new com.backbase.accesscontrol.assignpermissions.api.integration.v1.model.FunctionGroupNameIdentifier()
                        .name("business-function-group-name-2")
                        .serviceAgreementExternalId("parent-sa-external-id"))
                .dataGroups(List.of(new DataGroupNameIdentifier()
                    .name("data-group-name-3").serviceAgreementExternalId("sa-external-id")
                    .dataGroupType("ARRANGEMENTS")))
        );

        ArgumentCaptor<List<AssignUserPermissionsBatch>> argumentCaptor = ArgumentCaptor.forClass(List.class);
        verify(assignPermissionsIntegrationApi).batchUpdateUserPermissions(argumentCaptor.capture());
        assertEquals(expectedPermissions.size(), argumentCaptor.getValue().getFirst().getPermissions().size());
        assertTrue(argumentCaptor.getValue().getFirst().getPermissions().containsAll(expectedPermissions));
    }

    @Test
    void assignPermissionsBatchSendsEachFunctionGroupOnceWhenReferenceAndCopyAreVisible() {
        // Given: customer SA sees the reference job role of the master SA and a same-named local copy
        BatchProductGroupTask task = new BatchProductGroupTask().data(
            new BatchProductGroup().serviceAgreement(
                new ServiceAgreement().externalId("sa-external-id").internalId("sa-internal-id")));
        task.setIngestionMode(BatchProductIngestionMode.UPSERT);

        FunctionGroupItem copy = new FunctionGroupItem().id("copy-id").name("job-role")
            .serviceAgreementId("sa-internal-id").type(TypeEnum.CUSTOM);
        FunctionGroupItem reference = new FunctionGroupItem().id("reference-id").name("job-role")
            .serviceAgreementId("master-sa-internal-id").type(TypeEnum.REFERENCE);
        // copy first, so that picking "the first match by name" would select it
        when(functionGroupServiceApi.getFunctionGroups("sa-internal-id"))
            .thenReturn(Mono.just(new GetFunctionGroups().functionGroups(List.of(copy, reference))));

        BusinessFunctionGroup template = new BusinessFunctionGroup().name("job-role")
            .type(BusinessFunctionGroup.TypeEnum.TEMPLATE);
        subject.setupFunctionGroups(task, task.getData().getServiceAgreement(), List.of(template)).block();
        Assertions.assertEquals("reference-id", template.getId());

        // the user already holds the reference job role with a data group
        when(assignPermissionsServiceApi.getUserPermissions("user-internal-id", "sa-internal-id"))
            .thenReturn(Mono.just(new UserPermissions().permissions(List.of(
                new UserPermissionItem().functionGroupId("reference-id").dataGroupIds(Set.of("data-group-id-1"))))));
        when(serviceAgreementServiceApi.getServiceAgreementById("master-sa-internal-id"))
            .thenReturn(Mono.just(
                new com.backbase.accesscontrol.serviceagreement.api.service.v1.model.ServiceAgreement()
                    .id("master-sa-internal-id").externalId("master-sa-external-id")));
        when(dataGroupServiceApi.bulkSearchDataGroups(any()))
            .thenReturn(Mono.just(new GetDataGroups().dataGroups(List.of(
                new DataGroup().id("data-group-id-1").name("data-group-name-1").type("ARRANGEMENTS"),
                new DataGroup().id("data-group-id-2").name("data-group-name-2").type("ARRANGEMENTS")))));
        when(assignPermissionsIntegrationApi.batchUpdateUserPermissions(any())).thenReturn(Flux.empty());

        // When: the job role is assigned again, now with another data group
        subject.assignPermissionsBatch(task, Map.of(
            new User().internalId("user-internal-id").externalId("user-external-id"),
            Map.of(template, List.of(new BaseProductGroup().internalId("data-group-id-2"))))).block();

        // Then: one entry for {name, SA}, merged with the existing data group
        ArgumentCaptor<List<AssignUserPermissionsBatch>> captor = ArgumentCaptor.forClass(List.class);
        verify(assignPermissionsIntegrationApi).batchUpdateUserPermissions(captor.capture());
        var permissions = captor.getValue().getFirst().getPermissions();
        assertEquals(1, permissions.size());
        var permission = permissions.getFirst();
        assertEquals("job-role", permission.getFunctionGroup().getName());
        assertEquals("master-sa-external-id", permission.getFunctionGroup().getServiceAgreementExternalId());
        assertEquals(Set.of("data-group-name-1", "data-group-name-2"),
            permission.getDataGroups().stream().map(DataGroupNameIdentifier::getName)
                .collect(java.util.stream.Collectors.toSet()));
    }

    @Test
    void assignPermissionsBatch_noPermissions() {
        // Given
        BatchProductGroupTask batchProductGroupTask = new BatchProductGroupTask().data(
            new BatchProductGroup().serviceAgreement(
                new ServiceAgreement().externalId("sa-external-id").internalId("sa-internal-id"))
        );
        batchProductGroupTask.setIngestionMode(BatchProductIngestionMode.UPSERT);

        when(functionGroupServiceApi.getFunctionGroups("sa-internal-id"))
            .thenReturn(Mono.just(new GetFunctionGroups()
                .functionGroups(List.of(
                    new FunctionGroupItem().id("system-group-id-1").type(TypeEnum.SYSTEM),
                    new FunctionGroupItem().id("system-group-id-2").type(TypeEnum.REFERENCE),
                    new FunctionGroupItem().id("system-group-id-3").type(TypeEnum.SYSTEM)
                ))
            ));

        // When
        BatchProductGroupTask result = subject.assignPermissionsBatch(batchProductGroupTask, Map.of())
            .block();

        // Then
        Assertions.assertSame(batchProductGroupTask, result);

        verify(assignPermissionsIntegrationApi, never()).batchUpdateUserPermissions(anyList());
    }

    @Test
    void assignPermissionsBatchSkipsUserWithPendingPermissionAssignment() {
        when(accessControlProperties.isSkipPendingApprovals()).thenReturn(true);
        // Given: user-2 already has a permission assignment waiting for approval, user-1 does not
        BatchProductGroupTask task = givenReplaceTaskForTwoUsers();
        when(assignPermissionsIntegrationApi.batchUpdateUserPermissions(any())).thenReturn(Flux.just(
            assignPermissionsItem("user-1", HTTP_STATUS_OK, List.of()),
            assignPermissionsItem("user-2", HTTP_STATUS_BAD_REQUEST, List.of(
                "There is already pending permission assignment for the given user and service agreement"))));

        // When
        BatchProductGroupTask result = subject.assignPermissionsBatch(task, usersPermissionsForTwoUsers()).block();

        // Then: the ingestion goes on and only user-2 is reported as skipped
        Assertions.assertSame(task, result);
        assertThat(task.getHistory())
            .filteredOn(history -> history.getSeverity() != TaskHistory.Severity.INFO)
            .singleElement()
            .satisfies(history -> {
                assertThat(history.getSeverity()).isEqualTo(TaskHistory.Severity.WARN);
                assertThat(history.getResult()).isEqualTo("skipped");
                assertThat(history.getMessage()).contains("user-2", "sa-external-id", "waiting for approval");
            });
    }

    @Test
    void assignPermissionsBatchFailsOnOtherBadRequestItem() {
        when(accessControlProperties.isSkipPendingApprovals()).thenReturn(true);
        // Given: user-2 is refused for a reason other than a pending permission assignment
        BatchProductGroupTask task = givenReplaceTaskForTwoUsers();
        when(assignPermissionsIntegrationApi.batchUpdateUserPermissions(any())).thenReturn(Flux.just(
            assignPermissionsItem("user-1", HTTP_STATUS_OK, List.of()),
            assignPermissionsItem("user-2", HTTP_STATUS_BAD_REQUEST, List.of("Function group does not exist"))));

        // When / Then
        StepVerifier.create(subject.assignPermissionsBatch(task, usersPermissionsForTwoUsers()))
            .expectErrorSatisfies(e -> assertThat(e)
                .isInstanceOf(StreamTaskException.class)
                .cause()
                .isInstanceOf(WebClientResponseException.class)
                .hasMessageContaining("Function group does not exist"))
            .verify();
    }

    @Test
    void assignPermissionsBatchFailsOnBadRequestItemWithoutErrors() {
        when(accessControlProperties.isSkipPendingApprovals()).thenReturn(true);
        // Given: a refused item without error messages is not treated as a pending permission assignment
        BatchProductGroupTask task = givenReplaceTaskForTwoUsers();
        when(assignPermissionsIntegrationApi.batchUpdateUserPermissions(any())).thenReturn(Flux.just(
            assignPermissionsItem("user-2", HTTP_STATUS_BAD_REQUEST, null)));

        // When / Then
        StepVerifier.create(subject.assignPermissionsBatch(task, usersPermissionsForTwoUsers()))
            .expectError(StreamTaskException.class)
            .verify();
    }

    @Test
    void assignPermissionsBatchFailsOnServerErrorItemMentioningPendingAssignment() {
        when(accessControlProperties.isSkipPendingApprovals()).thenReturn(true);
        // Given: only a 400 item is a refused pending permission assignment
        BatchProductGroupTask task = givenReplaceTaskForTwoUsers();
        when(assignPermissionsIntegrationApi.batchUpdateUserPermissions(any())).thenReturn(Flux.just(
            assignPermissionsItem("user-2", HTTP_STATUS_INTERNAL_SERVER_ERROR, List.of(
                "There is already pending permission assignment for the given user and service agreement"))));

        // When / Then
        StepVerifier.create(subject.assignPermissionsBatch(task, usersPermissionsForTwoUsers()))
            .expectError(StreamTaskException.class)
            .verify();
    }

    @Test
    void assignPermissionsBatchFailsOnPendingPermissionAssignmentWhenSkippingIsOff() {
        // Given: skipping is off, which is the default
        BatchProductGroupTask task = givenReplaceTaskForTwoUsers();
        when(assignPermissionsIntegrationApi.batchUpdateUserPermissions(any())).thenReturn(Flux.just(
            assignPermissionsItem("user-2", HTTP_STATUS_BAD_REQUEST, List.of(
                "There is already pending permission assignment for the given user and service agreement"))));

        // When / Then
        StepVerifier.create(subject.assignPermissionsBatch(task, usersPermissionsForTwoUsers()))
            .expectError(StreamTaskException.class)
            .verify();
        assertThat(task.getHistory()).noneMatch(history -> history.getSeverity() == TaskHistory.Severity.WARN);
    }

    private static BatchProductGroupTask givenReplaceTaskForTwoUsers() {
        BatchProductGroupTask task = new BatchProductGroupTask().data(
            new BatchProductGroup().serviceAgreement(
                new ServiceAgreement().externalId("sa-external-id").internalId("sa-internal-id")));
        // REPLACE with complete data needs no lookups of existing permissions
        task.setIngestionMode(BatchProductIngestionMode.REPLACE);
        return task;
    }

    private static Map<User, Map<BusinessFunctionGroup, List<BaseProductGroup>>> usersPermissionsForTwoUsers() {
        Map<User, Map<BusinessFunctionGroup, List<BaseProductGroup>>> usersPermissions = new HashMap<>();
        for (String user : List.of("user-1", "user-2")) {
            usersPermissions.put(new User().internalId(user + "-internal-id").externalId(user),
                Map.of(new BusinessFunctionGroup().id("job-role-id").name("job-role")
                        .serviceAgreementId("sa-internal-id"),
                    List.of(new BaseProductGroup().internalId("data-group-id").name("data-group-name")
                        .productGroupType(BaseProductGroup.ProductGroupTypeEnum.ARRANGEMENTS))));
        }
        return usersPermissions;
    }

    private static com.backbase.accesscontrol.assignpermissions.api.integration.v1.model.BatchResponseItemExtended
        assignPermissionsItem(String externalUserId,
        com.backbase.accesscontrol.assignpermissions.api.integration.v1.model.BatchResponseItemExtended.StatusEnum status,
        List<String> errors) {
        return new com.backbase.accesscontrol.assignpermissions.api.integration.v1.model.BatchResponseItemExtended()
            .resourceId(externalUserId)
            .externalServiceAgreementId("sa-external-id")
            .status(status)
            .errors(errors);
    }

    @Test
    void assignPermissionsBatchIngestionModeReplace() {
        // Given
        BatchProductGroupTask batchProductGroupTask = new BatchProductGroupTask().data(
            new BatchProductGroup().serviceAgreement(
                new ServiceAgreement().externalId("sa-external-id").internalId("sa-internal-id"))
        );
        batchProductGroupTask.setIngestionMode(BatchProductIngestionMode.REPLACE);

        Map<BusinessFunctionGroup, List<BaseProductGroup>> baseProductGroupMap = new HashMap<>();
        baseProductGroupMap.put(new BusinessFunctionGroup().id("business-function-group-id-1")
                .serviceAgreementId("parent-sa-internal-id"),
            List.of(new BaseProductGroup().internalId("data-group-id-2")));
        baseProductGroupMap.put(new BusinessFunctionGroup().id("business-function-group-id-2")
                .serviceAgreementId("parent-sa-internal-id"),
            List.of(new BaseProductGroup().internalId("data-group-id-3")));
        baseProductGroupMap.put(new BusinessFunctionGroup().id("system-group-id-1")
                .serviceAgreementId("sa-internal-id"),
            List.of(new BaseProductGroup().internalId("data-group-id-4")));

        Map<User, Map<BusinessFunctionGroup, List<BaseProductGroup>>> usersPermissions = new HashMap<>();
        usersPermissions.put(
            new User().internalId("user-internal-id").externalId("user-external-id"),
            baseProductGroupMap
        );

        when(functionGroupServiceApi.bulkSearchFunctionGroups(any()))
            .thenReturn(Mono.just(new GetFunctionGroups().functionGroups(
                List.of(new FunctionGroupItem().id("system-group-id-1").name("system-group-name-1")
                        .serviceAgreementId("sa-internal-id"),
                    new FunctionGroupItem().id("business-function-group-id-1")
                        .name("business-function-group-name-1").serviceAgreementId("parent-sa-internal-id"),
                    new FunctionGroupItem().id("business-function-group-id-2")
                        .name("business-function-group-name-2").serviceAgreementId("parent-sa-internal-id")
                )
            )));
        when(serviceAgreementServiceApi.getServiceAgreementById("parent-sa-internal-id"))
            .thenReturn(
                Mono.just(
                    new com.backbase.accesscontrol.serviceagreement.api.service.v1.model.ServiceAgreement()
                        .id("parent-sa-internal-id").externalId("parent-sa-external-id")));
        when(dataGroupServiceApi.bulkSearchDataGroups(any()))
            .thenReturn(Mono.just(new GetDataGroups()
                .dataGroups(List.of(
                        new DataGroup().id("data-group-id-2").name("data-group-name-2").type("data-group-type-2"),
                        new DataGroup().id("data-group-id-3").name("data-group-name-3").type("data-group-type-3"),
                        new DataGroup().id("data-group-id-4").name("data-group-name-4").type("data-group-type-4")
                    )
                )
            ));

        when(assignPermissionsIntegrationApi.batchUpdateUserPermissions(any())).thenReturn(Flux.empty());

        // When
        BatchProductGroupTask result = subject.assignPermissionsBatch(batchProductGroupTask, usersPermissions)
            .block();

        // Then
        Assertions.assertSame(batchProductGroupTask, result);

        List<com.backbase.accesscontrol.assignpermissions.api.integration.v1.model.UserPermissionItem> expectedPermissions = List.of(
            new com.backbase.accesscontrol.assignpermissions.api.integration.v1.model.UserPermissionItem()
                .functionGroup(
                    new com.backbase.accesscontrol.assignpermissions.api.integration.v1.model.FunctionGroupNameIdentifier()
                        .name("system-group-name-1").serviceAgreementExternalId("sa-external-id"))
                .dataGroups(List.of(new DataGroupNameIdentifier()
                    .name("data-group-name-4").serviceAgreementExternalId("sa-external-id")
                    .dataGroupType("ARRANGEMENTS"))),
            new com.backbase.accesscontrol.assignpermissions.api.integration.v1.model.UserPermissionItem()
                .functionGroup(
                    new com.backbase.accesscontrol.assignpermissions.api.integration.v1.model.FunctionGroupNameIdentifier()
                        .name("business-function-group-name-1")
                        .serviceAgreementExternalId("parent-sa-external-id"))
                .dataGroups(List.of(new DataGroupNameIdentifier()
                    .name("data-group-name-2").serviceAgreementExternalId("sa-external-id")
                    .dataGroupType("ARRANGEMENTS"))),
            new com.backbase.accesscontrol.assignpermissions.api.integration.v1.model.UserPermissionItem()
                .functionGroup(
                    new com.backbase.accesscontrol.assignpermissions.api.integration.v1.model.FunctionGroupNameIdentifier()
                        .name("business-function-group-name-2")
                        .serviceAgreementExternalId("parent-sa-external-id"))
                .dataGroups(List.of(new DataGroupNameIdentifier()
                    .name("data-group-name-3").serviceAgreementExternalId("sa-external-id")
                    .dataGroupType("ARRANGEMENTS")))
        );

        ArgumentCaptor<List<AssignUserPermissionsBatch>> argumentCaptor = ArgumentCaptor.forClass(List.class);
        verify(assignPermissionsIntegrationApi).batchUpdateUserPermissions(argumentCaptor.capture());
        assertEquals(expectedPermissions.size(), argumentCaptor.getValue().getFirst().getPermissions().size());
        assertTrue(argumentCaptor.getValue().getFirst().getPermissions().containsAll(expectedPermissions));
    }

    @Test
    void shouldNotEnrichIfAllDataProvidedWhenAssignPermissionsBatchIngestionModeReplace() {
        // Given
        BatchProductGroupTask batchProductGroupTask = new BatchProductGroupTask().data(
            new BatchProductGroup().serviceAgreement(
                new ServiceAgreement().externalId("sa-external-id").internalId("sa-internal-id"))
        );
        batchProductGroupTask.setIngestionMode(BatchProductIngestionMode.REPLACE);

        Map<BusinessFunctionGroup, List<BaseProductGroup>> baseProductGroupMap = new HashMap<>();
        baseProductGroupMap.put(new BusinessFunctionGroup().id("business-function-group-id-1")
                .name("business-function-group-name-1")
                .serviceAgreementId("sa-internal-id"),
            List.of(new BaseProductGroup().internalId("data-group-id-2").name("data-group-name-2")
                .productGroupType(BaseProductGroup.ProductGroupTypeEnum.ARRANGEMENTS)));
        baseProductGroupMap.put(new BusinessFunctionGroup().id("business-function-group-id-2")
                .name("business-function-group-name-2")
                .serviceAgreementId("sa-internal-id"),
            List.of(new BaseProductGroup().internalId("data-group-id-3").name("data-group-name-3")
                .productGroupType(BaseProductGroup.ProductGroupTypeEnum.ARRANGEMENTS)));
        baseProductGroupMap.put(new BusinessFunctionGroup().id("system-group-id-1")
                .name("system-group-name-1")
                .serviceAgreementId("sa-internal-id"),
            List.of(new BaseProductGroup().internalId("data-group-id-4").name("data-group-name-4")
                .productGroupType(BaseProductGroup.ProductGroupTypeEnum.ARRANGEMENTS)));

        Map<User, Map<BusinessFunctionGroup, List<BaseProductGroup>>> usersPermissions = new HashMap<>();
        usersPermissions.put(
            new User().internalId("user-internal-id").externalId("user-external-id"),
            baseProductGroupMap
        );

        when(assignPermissionsIntegrationApi.batchUpdateUserPermissions(any())).thenReturn(Flux.empty());

        // When
        BatchProductGroupTask result = subject.assignPermissionsBatch(batchProductGroupTask, usersPermissions)
            .block();

        // Then
        Assertions.assertSame(batchProductGroupTask, result);

        List<com.backbase.accesscontrol.assignpermissions.api.integration.v1.model.UserPermissionItem> expectedPermissions = List.of(
            new com.backbase.accesscontrol.assignpermissions.api.integration.v1.model.UserPermissionItem()
                .functionGroup(
                    new com.backbase.accesscontrol.assignpermissions.api.integration.v1.model.FunctionGroupNameIdentifier()
                        .name("system-group-name-1").serviceAgreementExternalId("sa-external-id"))
                .dataGroups(List.of(new DataGroupNameIdentifier()
                    .name("data-group-name-4").serviceAgreementExternalId("sa-external-id")
                    .dataGroupType("ARRANGEMENTS"))),
            new com.backbase.accesscontrol.assignpermissions.api.integration.v1.model.UserPermissionItem()
                .functionGroup(
                    new com.backbase.accesscontrol.assignpermissions.api.integration.v1.model.FunctionGroupNameIdentifier()
                        .name("business-function-group-name-1")
                        .serviceAgreementExternalId("sa-external-id"))
                .dataGroups(List.of(new DataGroupNameIdentifier()
                    .name("data-group-name-2").serviceAgreementExternalId("sa-external-id")
                    .dataGroupType("ARRANGEMENTS"))),
            new com.backbase.accesscontrol.assignpermissions.api.integration.v1.model.UserPermissionItem()
                .functionGroup(
                    new com.backbase.accesscontrol.assignpermissions.api.integration.v1.model.FunctionGroupNameIdentifier()
                        .name("business-function-group-name-2")
                        .serviceAgreementExternalId("sa-external-id"))
                .dataGroups(List.of(new DataGroupNameIdentifier()
                    .name("data-group-name-3").serviceAgreementExternalId("sa-external-id")
                    .dataGroupType("ARRANGEMENTS")))
        );

        ArgumentCaptor<List<AssignUserPermissionsBatch>> argumentCaptor = ArgumentCaptor.forClass(List.class);
        verify(assignPermissionsIntegrationApi).batchUpdateUserPermissions(argumentCaptor.capture());
        assertEquals(expectedPermissions.size(), argumentCaptor.getValue().getFirst().getPermissions().size());
        assertTrue(argumentCaptor.getValue().getFirst().getPermissions().containsAll(expectedPermissions));
    }


    @Test
    void updateExistingDataGroupsBatchWithSameInDbsIngestionModeReplace() {
        // Given
        BatchProductGroupTask batchProductGroupTask = new BatchProductGroupTask();
        batchProductGroupTask.setIngestionMode(BatchProductIngestionMode.REPLACE);
        batchProductGroupTask.setBatchProductGroup(new BatchProductGroup().productGroups(
            List.of(new BaseProductGroup().name("Test product group"))));

        DataGroup dataGroupItemTemplateCustom = buildDataGroupItem("Repository Group Template Custom",
            "Repository Group Template Custom", "template-custom");
        DataGroup dataGroupItemEngagementTemplateCustom = buildDataGroupItem(
            "Repository Group Engagement Template Custom",
            "Repository Group Engagement Template Custom", "engagement-template-custom");
        DataGroup dataGroupItemEngagementTemplateNotification = buildDataGroupItem(
            "Repository Group Engagement Template Notification",
            "Repository Group Engagement Template Notification", "engagement-template-notification");

        BaseProductGroup baseProductGroupTemplateCustom = buildBaseProductGroup("Repository Group Template Custom",
            "Repository Group Template Custom", BaseProductGroup.ProductGroupTypeEnum.REPOSITORIES,
            "template-custom");
        BaseProductGroup baseProductGroupEngagementTemplateCustom = buildBaseProductGroup(
            "Repository Group Engagement Template Custom",
            "Repository Group Engagement Template Custom", BaseProductGroup.ProductGroupTypeEnum.REPOSITORIES,
            "engagement-template-custom");
        BaseProductGroup baseProductGroupEngagementTemplateNotification = buildBaseProductGroup(
            "Repository Group Engagement Template Notification",
            "Repository Group Engagement Template Notification", BaseProductGroup.ProductGroupTypeEnum.REPOSITORIES,
            "engagement-template-notification");

        when(arrangementsApi.postSearchArrangements(any()))
            .thenReturn(
                Mono.just(new ArrangementSearchesListResponse()
                    .arrangementElements(
                        List.of(
                            new ArrangementItem().id("template-custom-test")
                                .externalArrangementId("template-custom-test-ext"),
                            new ArrangementItem().id("engagement-template-custom-test")
                                .externalArrangementId("engagement-template-custom-test-ext"),
                            new ArrangementItem().id("engagement-template-notification-test")
                                .externalArrangementId("engagement-template-notification-test-ext")))));

        // When
        subject.updateExistingDataGroupsBatch(batchProductGroupTask,
                List.of(dataGroupItemTemplateCustom,
                    dataGroupItemEngagementTemplateCustom,
                    dataGroupItemEngagementTemplateNotification),
                List.of(baseProductGroupTemplateCustom,
                    baseProductGroupEngagementTemplateCustom,
                    baseProductGroupEngagementTemplateNotification))
            .block();

        // Then
        verify(dataGroupIntegrationApi, times(0)).batchUpdateDataItems(any());
    }

    @Test
    void updateExistingDataGroupsBatchWhenNoMatchingInDbsIngestionModeReplace() {
        // Given
        BatchProductGroupTask batchProductGroupTask = new BatchProductGroupTask();
        batchProductGroupTask.setIngestionMode(BatchProductIngestionMode.REPLACE);
        batchProductGroupTask.setBatchProductGroup(new BatchProductGroup().productGroups(
            List.of(new BaseProductGroup().name("Test product group"))));

        DataGroup unmatchedDataGroup1 = buildDataGroupItem(
            "Unmatched Data Group 1",
            "Unmatched Data Group 1",
            "unmatched-1"
        );
        DataGroup unmatchedDataGroup2 = buildDataGroupItem(
            "Unmatched Data Group 2",
            "Unmatched Data Group 2",
            "unmatched-2"
        );

        BaseProductGroup productGroup1 = buildBaseProductGroup(
            "Different Product Group 1",
            "Different Product Group 1",
            BaseProductGroup.ProductGroupTypeEnum.REPOSITORIES,
            "different-1"
        );
        BaseProductGroup productGroup2 = buildBaseProductGroup(
            "Different Product Group 2",
            "Different Product Group 2",
            BaseProductGroup.ProductGroupTypeEnum.REPOSITORIES,
            "different-2"
        );

        when(arrangementsApi.postSearchArrangements(any()))
            .thenReturn(Mono.just(new ArrangementSearchesListResponse()
                .arrangementElements(List.of(
                    new ArrangementItem().id("unmatched-1").externalArrangementId("ext-unmatched-1"),
                    new ArrangementItem().id("unmatched-2").externalArrangementId("ext-unmatched-2")
                ))));

        // When
        subject.updateExistingDataGroupsBatch(batchProductGroupTask,
                List.of(unmatchedDataGroup1, unmatchedDataGroup2),
                List.of(productGroup1, productGroup2))
            .block();

        // Then
        verify(dataGroupIntegrationApi, times(0)).batchUpdateDataItems(any());
    }

    @Test
    void updateExistingDataGroupsBatchWithMissingInDbsIngestionModeReplace() {
        // Given
        BatchProductGroupTask batchProductGroupTask = new BatchProductGroupTask();
        batchProductGroupTask.setIngestionMode(BatchProductIngestionMode.REPLACE);
        batchProductGroupTask.setBatchProductGroup(new BatchProductGroup().productGroups(
                List.of(new BaseProductGroup().name("Test product group")))
            .serviceAgreement(new ServiceAgreement().externalId("sa-internal-id")));

        DataGroup dataGroupItemTemplateCustom = buildDataGroupItem("Repository Group Template Custom",
            "Repository Group Template Custom");
        DataGroup dataGroupItemEngagementTemplateCustom = buildDataGroupItem(
            "Repository Group Engagement Template Custom",
            "Repository Group Engagement Template Custom");
        DataGroup dataGroupItemEngagementTemplateNotification = buildDataGroupItem(
            "Repository Group Engagement Template Notification",
            "Repository Group Engagement Template Notification");

        BaseProductGroup baseProductGroupTemplateCustom = buildBaseProductGroup("Repository Group Template Custom",
            "Repository Group Template Custom", BaseProductGroup.ProductGroupTypeEnum.REPOSITORIES,
            "template-custom");
        BaseProductGroup baseProductGroupEngagementTemplateCustom = buildBaseProductGroup(
            "Repository Group Engagement Template Custom",
            "Repository Group Engagement Template Custom", BaseProductGroup.ProductGroupTypeEnum.REPOSITORIES,
            "engagement-template-custom");
        BaseProductGroup baseProductGroupEngagementTemplateNotification = buildBaseProductGroup(
            "Repository Group Engagement Template Notification",
            "Repository Group Engagement Template Notification", BaseProductGroup.ProductGroupTypeEnum.REPOSITORIES,
            "engagement-template-notification");
        when(dataGroupIntegrationApi.batchUpdateDataItems(any())).thenReturn(
            Flux.just(new com.backbase.accesscontrol.datagroup.api.integration.v1.model.BatchResponseItemExtended()
                .status(StatusEnum.HTTP_STATUS_OK)
                .resourceId("test-resource-id")));

        // When
        subject.updateExistingDataGroupsBatch(batchProductGroupTask,
                List.of(dataGroupItemTemplateCustom,
                    dataGroupItemEngagementTemplateCustom,
                    dataGroupItemEngagementTemplateNotification),
                List.of(baseProductGroupTemplateCustom,
                    baseProductGroupEngagementTemplateCustom,
                    baseProductGroupEngagementTemplateNotification))
            .block();

        // Then
        verify(dataGroupIntegrationApi).batchUpdateDataItems(presentationDataGroupItemPutRequestBodyCaptor.capture());
        assertEquals(3, presentationDataGroupItemPutRequestBodyCaptor.getValue().stream()
            .map(DataItemBatchUpdate::getAction)
            .filter(com.backbase.accesscontrol.datagroup.api.integration.v1.model.Action.ADD::equals)
            .toList()
            .size());
    }

    @Test
    void updateExistingDataGroupsBatchWithIncorrectInDbsIngestionModeReplace() {
        // Given
        BatchProductGroupTask batchProductGroupTask = new BatchProductGroupTask();
        batchProductGroupTask.setIngestionMode(BatchProductIngestionMode.REPLACE);
        batchProductGroupTask.setBatchProductGroup(new BatchProductGroup().productGroups(
                List.of(new BaseProductGroup().name("Test product group")))
            .serviceAgreement(new ServiceAgreement().externalId("sa-external-id")));

        DataGroup dataGroupItemTemplateCustom = buildDataGroupItem("Repository Group Template Custom",
            "Repository Group Template Custom", "template-custom-test");
        DataGroup dataGroupItemEngagementTemplateCustom = buildDataGroupItem(
            "Repository Group Engagement Template Custom",
            "Repository Group Engagement Template Custom", "engagement-template-custom-test");
        DataGroup dataGroupItemEngagementTemplateNotification = buildDataGroupItem(
            "Repository Group Engagement Template Notification",
            "Repository Group Engagement Template Notification", "engagement-template-notification-test");

        BaseProductGroup baseProductGroupTemplateCustom = buildBaseProductGroup("Repository Group Template Custom",
            "Repository Group Template Custom", BaseProductGroup.ProductGroupTypeEnum.REPOSITORIES,
            "template-custom");
        BaseProductGroup baseProductGroupEngagementTemplateCustom = buildBaseProductGroup(
            "Repository Group Engagement Template Custom",
            "Repository Group Engagement Template Custom", BaseProductGroup.ProductGroupTypeEnum.REPOSITORIES,
            "engagement-template-custom");
        BaseProductGroup baseProductGroupEngagementTemplateNotification = buildBaseProductGroup(
            "Repository Group Engagement Template Notification",
            "Repository Group Engagement Template Notification", BaseProductGroup.ProductGroupTypeEnum.REPOSITORIES,
            "engagement-template-notification");

        when(arrangementsApi.postSearchArrangements(any()))
            .thenReturn(
                Mono.just(new ArrangementSearchesListResponse()
                    .arrangementElements(
                        List.of(
                            new ArrangementItem().id("template-custom-test")
                                .externalArrangementId("template-custom-test-ext"),
                            new ArrangementItem().id("engagement-template-custom-test")
                                .externalArrangementId("engagement-template-custom-test-ext"),
                            new ArrangementItem().id("engagement-template-notification-test")
                                .externalArrangementId("engagement-template-notification-test-ext")))));

        when(dataGroupIntegrationApi.batchUpdateDataItems(any()))
            .thenReturn(
                Flux.just(new com.backbase.accesscontrol.datagroup.api.integration.v1.model.BatchResponseItemExtended()
                    .status(StatusEnum.HTTP_STATUS_OK)
                    .resourceId("test-resource-id")));

        // When
        subject.updateExistingDataGroupsBatch(batchProductGroupTask,
                List.of(dataGroupItemTemplateCustom,
                    dataGroupItemEngagementTemplateCustom,
                    dataGroupItemEngagementTemplateNotification),
                List.of(baseProductGroupTemplateCustom,
                    baseProductGroupEngagementTemplateCustom,
                    baseProductGroupEngagementTemplateNotification))
            .block();

        // Then
        verify(dataGroupIntegrationApi).batchUpdateDataItems(presentationDataGroupItemPutRequestBodyCaptor.capture());
        List<DataItemBatchUpdate> actions = presentationDataGroupItemPutRequestBodyCaptor.getValue();
        assertEquals(6, actions.size());
        assertTrue(
            actionForItemIsPresent(actions, com.backbase.accesscontrol.datagroup.api.integration.v1.model.Action.REMOVE,
                "template-custom-test-ext"));
        assertTrue(
            actionForItemIsPresent(actions, com.backbase.accesscontrol.datagroup.api.integration.v1.model.Action.REMOVE,
                "engagement-template-custom-test-ext"));
        assertTrue(
            actionForItemIsPresent(actions, com.backbase.accesscontrol.datagroup.api.integration.v1.model.Action.REMOVE,
                "engagement-template-notification-test-ext"));
        assertTrue(
            actionForItemIsPresent(actions, com.backbase.accesscontrol.datagroup.api.integration.v1.model.Action.ADD,
                "template-custom-ext"));
        assertTrue(
            actionForItemIsPresent(actions, com.backbase.accesscontrol.datagroup.api.integration.v1.model.Action.ADD,
                "engagement-template-custom-ext"));
        assertTrue(
            actionForItemIsPresent(actions, com.backbase.accesscontrol.datagroup.api.integration.v1.model.Action.ADD,
                "engagement-template-notification-ext"));
    }

    @Test
    void updateExistingDataGroupsDoesNotRemoveCustomDataGroups() {
        // Given
        BatchProductGroupTask batchProductGroupTask = new BatchProductGroupTask();
        batchProductGroupTask.setIngestionMode(BatchProductIngestionMode.REPLACE);
        batchProductGroupTask.setBatchProductGroup(new BatchProductGroup().productGroups(
                List.of(new BaseProductGroup().name("Test product group")))
            .serviceAgreement(new ServiceAgreement().externalId("sa-external-id")));

        DataGroup existingDGroupItemCustom = buildDataGroupItem("Custom data group item",
            "custom desc", "custom-dg-item1", "custom-dg-item2");
        DataGroup existingDGroupItemRepository = buildDataGroupItem("Repository data group item",
            "rep desc", "repository-dg-item1");

        BaseProductGroup upsertProductGroupCustom = buildBaseProductGroup("Custom data group item",
            "custom desc", ProductGroupTypeEnum.CUSTOM,
            "custom-dg-item1", "custom-dg-item2");
        BaseProductGroup upsertProductGroupRepository = buildBaseProductGroup("Repository data group item",
            "rep desc", BaseProductGroup.ProductGroupTypeEnum.REPOSITORIES,
            "repository-dg-item2");

        when(arrangementsApi.postSearchArrangements(any()))
            .thenReturn(
                Mono.just(new ArrangementSearchesListResponse()
                    .arrangementElements(
                        List.of(
                            new ArrangementItem().id("custom-dg-item1").externalArrangementId("custom-dg-item1-ext"),
                            new ArrangementItem().id("custom-dg-item2").externalArrangementId("custom-dg-item2-ext"),
                            new ArrangementItem().id("repository-dg-item1").externalArrangementId("repository-dg-item1-ext")))));

        when(dataGroupIntegrationApi.batchUpdateDataItems(any()))
            .thenReturn(
                Flux.just(new com.backbase.accesscontrol.datagroup.api.integration.v1.model.BatchResponseItemExtended()
                    .status(StatusEnum.HTTP_STATUS_OK)
                    .resourceId("test-resource-id")));

        // When
        subject.updateExistingDataGroupsBatch(batchProductGroupTask,
                List.of(existingDGroupItemCustom, existingDGroupItemRepository),
                List.of(upsertProductGroupCustom, upsertProductGroupRepository))
            .block();

        // Then
        verify(dataGroupIntegrationApi).batchUpdateDataItems(presentationDataGroupItemPutRequestBodyCaptor.capture());
        List<DataItemBatchUpdate> actions = presentationDataGroupItemPutRequestBodyCaptor.getValue();
        assertEquals(2, actions.size());

        assertTrue(
            actionForItemIsPresent(actions, com.backbase.accesscontrol.datagroup.api.integration.v1.model.Action.ADD,
                "repository-dg-item2-ext"));
        assertTrue(
            actionForItemIsPresent(actions, com.backbase.accesscontrol.datagroup.api.integration.v1.model.Action.REMOVE,
                "repository-dg-item1-ext"));
        // the following assertions is to test if for some reason "custom-dg-item1" and "custom-dg-item2" ended up paired with "repository-dg-item*" ;)
        assertFalse(
            actionForItemIsPresent(actions, com.backbase.accesscontrol.datagroup.api.integration.v1.model.Action.REMOVE,
                "custom-dg-item1-ext"));
        assertFalse(
            actionForItemIsPresent(actions, com.backbase.accesscontrol.datagroup.api.integration.v1.model.Action.REMOVE,
                "custom-dg-item2-ext"));
        assertFalse(
            actionForItemIsPresent(actions, com.backbase.accesscontrol.datagroup.api.integration.v1.model.Action.ADD,
                "custom-dg-item1-ext"));
        assertFalse(
            actionForItemIsPresent(actions, com.backbase.accesscontrol.datagroup.api.integration.v1.model.Action.ADD,
                "custom-dg-item2-ext"));
    }

    @Test
    void updateArrangementDataGroupsWhenArrangementAlreadyExists() {
        BatchProductGroupTask batchProductGroupTask = new BatchProductGroupTask();
        batchProductGroupTask.setIngestionMode(BatchProductIngestionMode.REPLACE);
        batchProductGroupTask.setBatchProductGroup(new BatchProductGroup().productGroups(
            List.of(new BaseProductGroup().name("Test product group"))));

        DataGroup existingDGroup = new DataGroup().id("dgId1").name("arrangement1")
            .addItemsItem("debitAccountInId").serviceAgreementId("saInId");

        BaseProductGroup upsertProductGroupArrangement = new BaseProductGroup()
            .name("arrangement1")
            .internalId("dgId1")
            .productGroupType(ProductGroupTypeEnum.ARRANGEMENTS)
            .addCurrentAccountsItem(new CurrentAccount().internalId("debitAccountInId").name("arrangement1")
                .externalId("debitAccountExId"));

        when(arrangementsApi.postSearchArrangements(any()))
            .thenReturn(
                Mono.just(new ArrangementSearchesListResponse()
                    .arrangementElements(
                        List.of(
                            new ArrangementItem().id("debitAccountInId").externalArrangementId("debitAccountExId")))));

        subject.updateExistingDataGroupsBatch(batchProductGroupTask,
                List.of(existingDGroup),
                List.of(upsertProductGroupArrangement))
            .block();

        verify(dataGroupIntegrationApi, times(0)).batchUpdateDataGroups(any());

    }

    @Test
    void updateArrangementDataGroupsWhenArrangementItemDoesNotExist() {
        BatchProductGroupTask batchProductGroupTask = new BatchProductGroupTask();
        batchProductGroupTask.setIngestionMode(BatchProductIngestionMode.REPLACE);
        batchProductGroupTask.setBatchProductGroup(new BatchProductGroup().productGroups(
                List.of(new BaseProductGroup().name("Test product group")))
            .serviceAgreement(new ServiceAgreement().externalId("sa-external-id")));

        DataGroup existingDGroup = new DataGroup().id("debitAccountInId1").name("arrangement1")
            .addItemsItem("debitAccountExId1").serviceAgreementId("saInId");

        when(arrangementsApi.postSearchArrangements(any()))
            .thenReturn(
                Mono.just(new ArrangementSearchesListResponse()
                    .arrangementElements(
                        List.of(
                            new ArrangementItem().id("debitAccountExId1").externalArrangementId("debitAccountExId1")))));

        when(dataGroupIntegrationApi.batchUpdateDataItems(any()))
            .thenReturn(
                Flux.just(new com.backbase.accesscontrol.datagroup.api.integration.v1.model.BatchResponseItemExtended()
                    .status(StatusEnum.HTTP_STATUS_OK)
                    .resourceId("test-resource-id")));

        BaseProductGroup upsertProductGroupArrangement = new BaseProductGroup()
            .name("arrangement1")
            .internalId("debitAccountInId")
            .productGroupType(ProductGroupTypeEnum.ARRANGEMENTS)
            .addCurrentAccountsItem(new CurrentAccount().name("arrangement1").internalId("debitAccountInId2")
                .externalId("debitAccountExId2"));

        subject.updateExistingDataGroupsBatch(batchProductGroupTask,
                List.of(existingDGroup),
                List.of(upsertProductGroupArrangement))
            .block();

        verify(dataGroupIntegrationApi).batchUpdateDataItems(presentationDataGroupItemPutRequestBodyCaptor.capture());
        List<DataItemBatchUpdate> actions = presentationDataGroupItemPutRequestBodyCaptor.getValue();
        assertEquals(2, actions.size());
        assertTrue(
            actionForItemIsPresent(actions, com.backbase.accesscontrol.datagroup.api.integration.v1.model.Action.ADD,
                "debitAccountExId2"));
        assertTrue(
            actionForItemIsPresent(actions, com.backbase.accesscontrol.datagroup.api.integration.v1.model.Action.REMOVE,
                "debitAccountExId1"));
    }

    @Test
    void updateExistingDataGroupsHandleError() {

        BatchProductGroupTask batchProductGroupTask = new BatchProductGroupTask();
        batchProductGroupTask.setIngestionMode(BatchProductIngestionMode.REPLACE);
        batchProductGroupTask.setBatchProductGroup(new BatchProductGroup()
            .serviceAgreement(new ServiceAgreement())
            .productGroups(List.of(new BaseProductGroup().name("Test product group"))));

        DataGroup existingDGroupItemCustom = buildDataGroupItem("Custom data group item",
            "custom desc", "custom-dg-item1");

        BaseProductGroup upsertProductGroupCustom = buildBaseProductGroup("Custom data group item",
            "custom desc", ProductGroupTypeEnum.CUSTOM,
            "custom-dg-item2");

        when(arrangementsApi.postSearchArrangements(any()))
            .thenReturn(
                Mono.just(new ArrangementSearchesListResponse()
                    .arrangementElements(
                        List.of(
                            new ArrangementItem().id("custom-dg-item1").externalArrangementId("custom-dg-item1-ext")))));

        when(dataGroupIntegrationApi.batchUpdateDataItems(any())).thenReturn(
            Flux.error(WebClientResponseException.create(500, "Internal error", null, null, null, null)));

        assertThrows(StreamTaskException.class,
            () -> subject.updateExistingDataGroupsBatch(batchProductGroupTask, List.of(existingDGroupItemCustom),
                List.of(upsertProductGroupCustom)).block());

        assertEquals("Failed to update product groups", batchProductGroupTask.getError());
    }

    @Test
    void updateExistingDataGroupsBatchWithEmptyDbsIngestionModeReplace() {
        // Given
        BatchProductGroupTask batchProductGroupTask = new BatchProductGroupTask();
        batchProductGroupTask.setIngestionMode(BatchProductIngestionMode.REPLACE);
        batchProductGroupTask.setBatchProductGroup(new BatchProductGroup().productGroups(
            List.of(new BaseProductGroup().name("Test product group"))));

        BaseProductGroup baseProductGroupTemplateCustom = buildBaseProductGroup("Repository Group Template Custom",
            "Repository Group Template Custom", BaseProductGroup.ProductGroupTypeEnum.REPOSITORIES,
            "template-custom");
        BaseProductGroup baseProductGroupEngagementTemplateCustom = buildBaseProductGroup(
            "Repository Group Engagement Template Custom",
            "Repository Group Engagement Template Custom", BaseProductGroup.ProductGroupTypeEnum.REPOSITORIES,
            "engagement-template-custom");
        BaseProductGroup baseProductGroupEngagementTemplateNotification = buildBaseProductGroup(
            "Repository Group Engagement Template Notification",
            "Repository Group Engagement Template Notification", BaseProductGroup.ProductGroupTypeEnum.REPOSITORIES,
            "engagement-template-notification");

        // When
        subject.updateExistingDataGroupsBatch(batchProductGroupTask,
                List.of(),
                List.of(baseProductGroupTemplateCustom,
                    baseProductGroupEngagementTemplateCustom,
                    baseProductGroupEngagementTemplateNotification))
            .block();

        // Then
        verify(dataGroupIntegrationApi, times(0)).batchUpdateDataItems(any());
        verifyNoInteractions(arrangementsApi);
    }


    @Test
    void assignPermissionsBatchEmptyExistingPermissions() {
        // Given
        BatchProductGroupTask batchProductGroupTask = new BatchProductGroupTask().data(
            new BatchProductGroup().serviceAgreement(
                new ServiceAgreement().externalId("sa-external-id").internalId("sa-internal-id"))
        );
        batchProductGroupTask.setIngestionMode(BatchProductIngestionMode.UPSERT);

        Map<BusinessFunctionGroup, List<BaseProductGroup>> baseProductGroupMap = new HashMap<>();
        baseProductGroupMap.put(new BusinessFunctionGroup().id("business-function-group-id-1")
                .serviceAgreementId("parent-sa-internal-id"),
            List.of(new BaseProductGroup().internalId("data-group-id-2")));
        baseProductGroupMap.put(new BusinessFunctionGroup().id("business-function-group-id-2")
                .serviceAgreementId("parent-sa-internal-id"),
            List.of(new BaseProductGroup().internalId("data-group-id-3")));
        baseProductGroupMap.put(new BusinessFunctionGroup().id("system-group-id-1")
                .serviceAgreementId("sa-internal-id"),
            List.of(new BaseProductGroup().internalId("data-group-id-4")));

        Map<User, Map<BusinessFunctionGroup, List<BaseProductGroup>>> usersPermissions = new HashMap<>();
        usersPermissions.put(
            new User().internalId("user-internal-id").externalId("user-external-id"),
            baseProductGroupMap
        );

        when(functionGroupServiceApi.getFunctionGroups("sa-internal-id"))
            .thenReturn(Mono.just(new GetFunctionGroups()
                .functionGroups(List.of(
                    new FunctionGroupItem().id("system-group-id-1").type(TypeEnum.SYSTEM),
                    new FunctionGroupItem().id("system-group-id-2").type(TypeEnum.REFERENCE),
                    new FunctionGroupItem().id("system-group-id-3").type(TypeEnum.SYSTEM)
                ))
            ));

        when(assignPermissionsServiceApi.getUserPermissions("user-internal-id", "sa-internal-id"))
            .thenReturn(Mono.just(new UserPermissions().permissions(List.of())));

        when(functionGroupServiceApi.bulkSearchFunctionGroups(any()))
            .thenReturn(Mono.just(new GetFunctionGroups().functionGroups(
                List.of(new FunctionGroupItem().id("system-group-id-1").name("system-group-name-1")
                        .serviceAgreementId("sa-internal-id"),
                    new FunctionGroupItem().id("business-function-group-id-1")
                        .name("business-function-group-name-1").serviceAgreementId("parent-sa-internal-id"),
                    new FunctionGroupItem().id("business-function-group-id-2")
                        .name("business-function-group-name-2").serviceAgreementId("parent-sa-internal-id")
                )
            )));
        when(serviceAgreementServiceApi.getServiceAgreementById("parent-sa-internal-id"))
            .thenReturn(
                Mono.just(
                    new com.backbase.accesscontrol.serviceagreement.api.service.v1.model.ServiceAgreement()
                        .id("parent-sa-internal-id").externalId("parent-sa-external-id")));
        when(dataGroupServiceApi.bulkSearchDataGroups(any()))
            .thenReturn(Mono.just(new GetDataGroups()
                .dataGroups(List.of(
                        new DataGroup().id("data-group-id-2").name("data-group-name-2").type("data-group-type-2"),
                        new DataGroup().id("data-group-id-3").name("data-group-name-3").type("data-group-type-3"),
                        new DataGroup().id("data-group-id-4").name("data-group-name-4").type("data-group-type-4")
                    )
                )
            ));

        when(assignPermissionsIntegrationApi.batchUpdateUserPermissions(any())).thenReturn(Flux.empty());

        // When
        BatchProductGroupTask result = subject.assignPermissionsBatch(batchProductGroupTask, usersPermissions)
            .block();

        // Then
        Assertions.assertSame(batchProductGroupTask, result);

        List<com.backbase.accesscontrol.assignpermissions.api.integration.v1.model.UserPermissionItem> expectedPermissions = List.of(
            new com.backbase.accesscontrol.assignpermissions.api.integration.v1.model.UserPermissionItem()
                .functionGroup(
                    new com.backbase.accesscontrol.assignpermissions.api.integration.v1.model.FunctionGroupNameIdentifier()
                        .name("system-group-name-1").serviceAgreementExternalId("sa-external-id"))
                .dataGroups(List.of(new DataGroupNameIdentifier()
                    .name("data-group-name-4").serviceAgreementExternalId("sa-external-id")
                    .dataGroupType("ARRANGEMENTS"))),
            new com.backbase.accesscontrol.assignpermissions.api.integration.v1.model.UserPermissionItem()
                .functionGroup(
                    new com.backbase.accesscontrol.assignpermissions.api.integration.v1.model.FunctionGroupNameIdentifier()
                        .name("business-function-group-name-1")
                        .serviceAgreementExternalId("parent-sa-external-id"))
                .dataGroups(List.of(new DataGroupNameIdentifier()
                    .name("data-group-name-2").serviceAgreementExternalId("sa-external-id")
                    .dataGroupType("ARRANGEMENTS"))),
            new com.backbase.accesscontrol.assignpermissions.api.integration.v1.model.UserPermissionItem()
                .functionGroup(
                    new com.backbase.accesscontrol.assignpermissions.api.integration.v1.model.FunctionGroupNameIdentifier()
                        .name("business-function-group-name-2")
                        .serviceAgreementExternalId("parent-sa-external-id"))
                .dataGroups(List.of(new DataGroupNameIdentifier()
                    .name("data-group-name-3").serviceAgreementExternalId("sa-external-id")
                    .dataGroupType("ARRANGEMENTS")))
        );

        ArgumentCaptor<List<AssignUserPermissionsBatch>> argumentCaptor = ArgumentCaptor.forClass(List.class);
        verify(assignPermissionsIntegrationApi).batchUpdateUserPermissions(argumentCaptor.capture());
        assertEquals(expectedPermissions.size(), argumentCaptor.getValue().getFirst().getPermissions().size());
        assertTrue(argumentCaptor.getValue().getFirst().getPermissions().containsAll(expectedPermissions));
    }

    @Test
    void assignPermissionsBatchOnlySystemFunctionGroupExists() {
        // Given
        BatchProductGroupTask batchProductGroupTask = new BatchProductGroupTask().data(
            new BatchProductGroup().serviceAgreement(
                new ServiceAgreement().externalId("sa-external-id").internalId("sa-internal-id"))
        );
        batchProductGroupTask.setIngestionMode(BatchProductIngestionMode.UPSERT);

        Map<BusinessFunctionGroup, List<BaseProductGroup>> baseProductGroupMap = new HashMap<>();
        baseProductGroupMap.put(new BusinessFunctionGroup().id("business-function-group-id-1")
                .serviceAgreementId("parent-sa-internal-id"),
            List.of(new BaseProductGroup().internalId("data-group-id-2")));
        baseProductGroupMap.put(new BusinessFunctionGroup().id("business-function-group-id-2")
                .serviceAgreementId("parent-sa-internal-id"),
            List.of(new BaseProductGroup().internalId("data-group-id-3")));

        Map<User, Map<BusinessFunctionGroup, List<BaseProductGroup>>> usersPermissions = new HashMap<>();
        usersPermissions.put(
            new User().internalId("user-internal-id").externalId("user-external-id"),
            baseProductGroupMap
        );

        when(functionGroupServiceApi.getFunctionGroups("sa-internal-id"))
            .thenReturn(Mono.just(new GetFunctionGroups()
                .functionGroups(List.of(
                    new FunctionGroupItem().id("system-group-id-1").type(TypeEnum.SYSTEM),
                    new FunctionGroupItem().id("system-group-id-2").type(TypeEnum.SYSTEM),
                    new FunctionGroupItem().id("system-group-id-3").type(TypeEnum.SYSTEM)
                ))
            ));

        when(assignPermissionsServiceApi.getUserPermissions("user-internal-id", "sa-internal-id"))
            .thenReturn(Mono.just(new UserPermissions().permissions(List.of(
                new UserPermissionItem().functionGroupId("system-group-id-1").dataGroupIds(Set.of()),
                new UserPermissionItem().functionGroupId("system-group-id-2").dataGroupIds(Set.of()),
                new UserPermissionItem().functionGroupId("system-group-id-3").dataGroupIds(Set.of())
            ))));

        when(functionGroupServiceApi.bulkSearchFunctionGroups(any()))
            .thenReturn(Mono.just(new GetFunctionGroups().functionGroups(
                List.of(new FunctionGroupItem().id("business-function-group-id-1")
                        .name("business-function-group-name-1").serviceAgreementId("parent-sa-internal-id"),
                    new FunctionGroupItem().id("business-function-group-id-2")
                        .name("business-function-group-name-2").serviceAgreementId("parent-sa-internal-id")
                )
            )));
        when(serviceAgreementServiceApi.getServiceAgreementById("parent-sa-internal-id"))
            .thenReturn(
                Mono.just(
                    new com.backbase.accesscontrol.serviceagreement.api.service.v1.model.ServiceAgreement()
                        .id("parent-sa-internal-id").externalId("parent-sa-external-id")));
        when(dataGroupServiceApi.bulkSearchDataGroups(any()))
            .thenReturn(Mono.just(new GetDataGroups()
                .dataGroups(List.of(
                        new DataGroup().id("data-group-id-2").name("data-group-name-2").type("data-group-type-2"),
                        new DataGroup().id("data-group-id-3").name("data-group-name-3").type("data-group-type-3")
                    )
                )
            ));

        when(assignPermissionsIntegrationApi.batchUpdateUserPermissions(any())).thenReturn(Flux.empty());

        // When
        BatchProductGroupTask result = subject.assignPermissionsBatch(batchProductGroupTask, usersPermissions)
            .block();

        // Then
        Assertions.assertSame(batchProductGroupTask, result);

        List<com.backbase.accesscontrol.assignpermissions.api.integration.v1.model.UserPermissionItem> expectedPermissions = List.of(
            new com.backbase.accesscontrol.assignpermissions.api.integration.v1.model.UserPermissionItem()
                .functionGroup(
                    new com.backbase.accesscontrol.assignpermissions.api.integration.v1.model.FunctionGroupNameIdentifier()
                        .name("business-function-group-name-1")
                        .serviceAgreementExternalId("parent-sa-external-id"))
                .dataGroups(List.of(new DataGroupNameIdentifier()
                    .name("data-group-name-2").serviceAgreementExternalId("sa-external-id")
                    .dataGroupType("ARRANGEMENTS"))),
            new com.backbase.accesscontrol.assignpermissions.api.integration.v1.model.UserPermissionItem()
                .functionGroup(
                    new com.backbase.accesscontrol.assignpermissions.api.integration.v1.model.FunctionGroupNameIdentifier()
                        .name("business-function-group-name-2")
                        .serviceAgreementExternalId("parent-sa-external-id"))
                .dataGroups(List.of(new DataGroupNameIdentifier()
                    .name("data-group-name-3").serviceAgreementExternalId("sa-external-id")
                    .dataGroupType("ARRANGEMENTS")))
        );

        ArgumentCaptor<List<AssignUserPermissionsBatch>> argumentCaptor = ArgumentCaptor.forClass(List.class);
        verify(assignPermissionsIntegrationApi).batchUpdateUserPermissions(argumentCaptor.capture());
        assertEquals(expectedPermissions.size(), argumentCaptor.getValue().getFirst().getPermissions().size());
        assertTrue(argumentCaptor.getValue().getFirst().getPermissions().containsAll(expectedPermissions));
    }

    @Test
    void deleteFunctionGroupsForServiceAgreement_noneTypeConfigured_doesNotInvokeDeletion() {
        String internalSaId = "sa-internal-id";
        String externalSaId = "external-id";

        when(configurationProperties.getFunctionGroupItemType()).thenReturn(
            DeletionProperties.FunctionGroupItemType.NONE);

        subject.deleteFunctionGroupsForServiceAgreement(internalSaId, externalSaId).block();

        verify(functionGroupIntegrationApi, times(0)).batchDeleteFunctionGroups(any());
    }

    @Test
    void deleteFunctionGroupsForServiceAgreement_templateTypeConfigured_deletesOnlyTemplateType() {
        String internalSaId = "sa-internal-id";
        String externalSaId = "external-id";

        FunctionGroupItem systemFunctionGroup = new FunctionGroupItem().id("system-group-id-1")
            .name("SYSTEM_FUNCTION_GROUP")
            .serviceAgreementId(internalSaId)
            .type(TypeEnum.SYSTEM);

        FunctionGroupItem templateFunctionGroup = new FunctionGroupItem().id("template-group-id-2").name("Full access")
            .serviceAgreementId(internalSaId)
            .type(TypeEnum.REFERENCE);

        when(functionGroupServiceApi.getFunctionGroups(internalSaId))
            .thenReturn(Mono.just(new GetFunctionGroups()
                .functionGroups(List.of(systemFunctionGroup, templateFunctionGroup))));

        when(functionGroupIntegrationApi.batchDeleteFunctionGroups(any())).thenReturn(Flux.empty());

        when(configurationProperties.getFunctionGroupItemType()).thenReturn(
            DeletionProperties.FunctionGroupItemType.TEMPLATE);

        subject.deleteFunctionGroupsForServiceAgreement(internalSaId, externalSaId).block();

        ArgumentCaptor<List<FunctionGroupNameIdentifier>> captor = ArgumentCaptor.forClass(List.class);
        verify(functionGroupIntegrationApi).batchDeleteFunctionGroups(captor.capture());

        List<FunctionGroupNameIdentifier> value = captor.getValue();
        assertEquals(templateFunctionGroup.getName(), value.get(0).getName());
        assertEquals(externalSaId, value.get(0).getServiceAgreementExternalId());
    }

    @Test
    void testUpdateServiceAgreementItem() {
        StreamTask streamTask = Mockito.mock(StreamTask.class);

        ServiceAgreement serviceAgreement = new ServiceAgreement();
        serviceAgreement.setExternalId("external-id");
        serviceAgreement.setInternalId("internal-id");
        serviceAgreement.setName("name");

        when(serviceAgreementServiceApi.putServiceAgreement(any(), any())).thenReturn(Mono.empty());

        Mono<ServiceAgreement> resultMono = subject.updateServiceAgreementItem(streamTask, serviceAgreement);

        StepVerifier.create(resultMono)
            .expectNext(serviceAgreement)
            .verifyComplete();

        verify(serviceAgreementServiceApi, times(1))
            .putServiceAgreement("internal-id", new ServiceAgreementUpdateRequest()
                .name("name")
                .externalId("external-id"));

    }

    @Test
    void testUpdateServiceAgreementItemFailed() {
        StreamTask streamTask = Mockito.mock(StreamTask.class);

        ServiceAgreement serviceAgreement = new ServiceAgreement();
        serviceAgreement.setExternalId("external-id");
        serviceAgreement.setInternalId("internal-id");

        when(serviceAgreementServiceApi.putServiceAgreement(any(), any()))
            .thenReturn(Mono.error(new WebClientResponseException(BAD_REQUEST, "Bad request", null, null, null, null)));

        Mono<ServiceAgreement> resultMono = subject.updateServiceAgreementItem(streamTask, serviceAgreement);

        StepVerifier.create(resultMono)
            .verifyError(StreamTaskException.class);

        verify(serviceAgreementServiceApi, times(1))
            .putServiceAgreement(eq("internal-id"), any());
    }

    private void thenRegularUsersUpdateCall(String expectedSaExId, Action expectedAction,
        String... expectedUserIds) {
        ServiceAgreementUsersBatchUpdateRequest expectedRegularUserAddUpdate =
            new ServiceAgreementUsersBatchUpdateRequest().action(expectedAction)
                .users(Stream.of(expectedUserIds).map(userId -> new ServiceAgreementUserExternal()
                    .externalUserId(userId).externalServiceAgreementId(expectedSaExId)).collect(Collectors.toList()));
        verify(serviceAgreementIntegrationApi, times(1))
            .batchUpdateServiceAgreementUsers(eq(expectedRegularUserAddUpdate));
    }

    private void thenUpdateParticipantsCall(InOrder validator, String expectedSaExId, Action expectedAction,
        ExpectedParticipantUpdate... expectedParticipants) {
        List<UpdateParticipantItem> expectedRequest = Stream.of(expectedParticipants)
            .map(ep -> new UpdateParticipantItem()
                .externalServiceAgreementId(expectedSaExId).externalLegalEntityId(ep.exId)
                .sharingAccounts(ep.sharingAccounts).sharingUsers(ep.sharingAccounts).action(expectedAction))
            .collect(Collectors.toList());
        validator.verify(serviceAgreementIntegrationApi).batchUpdateParticipants(eq(expectedRequest));
    }

    private ServiceAgreement buildInputServiceAgreement(String saInternalId, String saExternalId, String description,
        String name) {
        return new ServiceAgreement()
            .internalId(saInternalId)
            .externalId(saExternalId)
            .description(description)
            .status(ENABLED)
            .name(name)
            .validFrom(VALID_FROM)
            .validUntil(VALID_UNTIL);
    }

    private DataGroup buildDataGroupItem(String name, String description, String... items) {
        return new DataGroup()
            .name(name)
            .description(description)
            .items(Set.of(items));
    }

    private BaseProductGroup buildBaseProductGroup(String name, String description,
        BaseProductGroup.ProductGroupTypeEnum productGroupTypeEnum, String... dataGroupItemId) {
        ProductGroup productGroup = new ProductGroup();
        productGroup.setName(name);
        productGroup.setDescription(description);
        productGroup.setProductGroupType(productGroupTypeEnum);
        productGroup.setCustomDataGroupItems(Arrays.stream(dataGroupItemId)
            .map(dgi -> new CustomDataGroupItem().internalId(dgi).externalId(dgi + "-ext")).toList());
        return productGroup;
    }

    private boolean actionForItemIsPresent(List<DataItemBatchUpdate> actions,
        com.backbase.accesscontrol.datagroup.api.integration.v1.model.Action expectedAction, String expectedItem) {
        return actions.stream().anyMatch(a -> a.getAction().equals(expectedAction)
            && a.getDataItems().stream().anyMatch(expectedItem::equals));
    }

    @AllArgsConstructor
    private static class ExpectedParticipantUpdate {

        String exId;
        boolean sharingAccounts;
        boolean sharingUsers;
    }

    @Test
    void testGetUserContextsByUserId_success() {
        var getContexts = new GetContexts().contextServiceAgreements(
            List.of(new ContextServiceAgreement().id("sa_id"))).totalCount(1L);

        when(userContextApi.getUserContexts(anyString(), any(), any(), any()))
            .thenReturn(Mono.just(getContexts));
        when(accessControlProperties.getUserContextPageSize()).thenReturn(10);

        StepVerifier.create(subject.getUserContextsByUserId(userInternalId))
            .expectNextMatches(serviceAgreements -> serviceAgreements.size() == 1)
            .verifyComplete();

        verify(userContextApi).getUserContexts(userInternalId, null, 0, 10);
        verify(accessControlProperties).getUserContextPageSize();
    }

    @Test
    void testGetUserContextsByUserId_emptyResult() {
        when(userContextApi.getUserContexts(anyString(), any(), any(), any()))
            .thenReturn(Mono.just(getEmptyContext()));
        when(accessControlProperties.getUserContextPageSize()).thenReturn(10);

        StepVerifier.create(subject.getUserContextsByUserId(userInternalId))
            .expectNext(Collections.emptyList())
            .verifyComplete();

        verify(userContextApi).getUserContexts(userInternalId, null, 0, 10);
        verify(accessControlProperties).getUserContextPageSize();
    }

    private GetContexts getEmptyContext() {
        return new GetContexts().contextServiceAgreements(Collections.emptyList()).totalCount(0L);
    }

    @Test
    void testGetUserContextsByUserId_webClientResponseException4xx() {
        when(userContextApi.getUserContexts(anyString(), any(), any(), any()))
            .thenReturn(Mono.error(new WebClientResponseException("Not Found", 404, "Not Found", null, null, null)));
        when(accessControlProperties.getUserContextPageSize()).thenReturn(10);

        StepVerifier.create(subject.getUserContextsByUserId(userInternalId))
            .expectErrorMatches(throwable -> throwable instanceof WebClientResponseException
                && HttpStatus.NOT_FOUND.equals(((WebClientResponseException) throwable).getStatusCode()))
            .verify();
        verify(userContextApi).getUserContexts(userInternalId, null, 0, 10);
        verify(accessControlProperties).getUserContextPageSize();
    }

    @Test
    void testGetUserContextsByUserId_nullFrom() {
        when(userContextApi.getUserContexts(anyString(), any(), any(), any()))
            .thenReturn(Mono.just(getEmptyContext()));
        when(accessControlProperties.getUserContextPageSize()).thenReturn(10);

        StepVerifier.create(subject.getUserContextsByUserId(userInternalId))
            .expectNextMatches(List::isEmpty)
            .verifyComplete();

        verify(userContextApi).getUserContexts(userInternalId, null, 0, 10);
        verify(accessControlProperties).getUserContextPageSize();
    }

    @Test
    void testGetUserContextsByUserId_pagination() {
        var page1 = new GetContexts().contextServiceAgreements(List.of(new ContextServiceAgreement().id("sa_1")))
            .totalCount(2L);
        var page2 = new GetContexts().contextServiceAgreements(List.of(new ContextServiceAgreement().id("sa_2")))
            .totalCount(2L);

        when(userContextApi.getUserContexts(eq(userInternalId), any(), eq(0), any()))
            .thenReturn(Mono.just(page1));
        when(userContextApi.getUserContexts(eq(userInternalId), any(), eq(1), any()))
            .thenReturn(Mono.just(page2));
        when(accessControlProperties.getUserContextPageSize()).thenReturn(1);

        StepVerifier.create(subject.getUserContextsByUserId(userInternalId))
            .expectNextMatches(serviceAgreements -> serviceAgreements.size() == 2
                && serviceAgreements.stream().anyMatch(sa -> sa.getInternalId().equals("sa_1"))
                && serviceAgreements.stream().anyMatch(sa -> sa.getInternalId().equals("sa_2")))
            .verifyComplete();

        verify(userContextApi, times(1)).getUserContexts(eq(userInternalId), any(), eq(0), any());
        verify(userContextApi, times(1)).getUserContexts(eq(userInternalId), any(), eq(1), any());
        verify(accessControlProperties).getUserContextPageSize();
    }

    @Test
    void testGetUserContextsByUserId_paginationLargeNumber() {
        var page1 = new GetContexts().contextServiceAgreements(
            Collections.nCopies(25, new ContextServiceAgreement().id("sa_1"))).totalCount(120L);
        var page2 = new GetContexts().contextServiceAgreements(
            Collections.nCopies(25, new ContextServiceAgreement().id("sa_2"))).totalCount(120L);
        var page3 = new GetContexts().contextServiceAgreements(
            Collections.nCopies(25, new ContextServiceAgreement().id("sa_3"))).totalCount(120L);
        var page4 = new GetContexts().contextServiceAgreements(
            Collections.nCopies(25, new ContextServiceAgreement().id("sa_4"))).totalCount(120L);
        var page5 = new GetContexts().contextServiceAgreements(
            Collections.nCopies(20, new ContextServiceAgreement().id("sa_5"))).totalCount(120L);

        when(userContextApi.getUserContexts(eq(userInternalId), any(), eq(0), any()))
            .thenReturn(Mono.just(page1));
        when(userContextApi.getUserContexts(eq(userInternalId), any(), eq(1), any()))
            .thenReturn(Mono.just(page2));
        when(userContextApi.getUserContexts(eq(userInternalId), any(), eq(2), any()))
            .thenReturn(Mono.just(page3));
        when(userContextApi.getUserContexts(eq(userInternalId), any(), eq(3), any()))
            .thenReturn(Mono.just(page4));
        when(userContextApi.getUserContexts(eq(userInternalId), any(), eq(4), any()))
            .thenReturn(Mono.just(page5));
        when(accessControlProperties.getUserContextPageSize()).thenReturn(25);

        StepVerifier.create(subject.getUserContextsByUserId(userInternalId))
            .expectNextMatches(serviceAgreements -> serviceAgreements.size() == 120)
            .verifyComplete();

        verify(userContextApi, times(1)).getUserContexts(eq(userInternalId), any(), eq(0), any());
        verify(userContextApi, times(1)).getUserContexts(eq(userInternalId), any(), eq(1), any());
        verify(userContextApi, times(1)).getUserContexts(eq(userInternalId), any(), eq(2), any());
        verify(userContextApi, times(1)).getUserContexts(eq(userInternalId), any(), eq(3), any());
        verify(userContextApi, times(1)).getUserContexts(eq(userInternalId), any(), eq(4), any());
        verify(accessControlProperties).getUserContextPageSize();
    }

    @Test
    void testGetUserContextsByUserId_paginationEdgeCases() {
        var page1 = new GetContexts().contextServiceAgreements(
            Collections.nCopies(10, new ContextServiceAgreement().id("sa_1"))).totalCount(11L);
        var page2 = new GetContexts().contextServiceAgreements(
            Collections.nCopies(1, new ContextServiceAgreement().id("sa_2"))).totalCount(11L);

        when(userContextApi.getUserContexts(eq(userInternalId), any(), eq(0), any()))
            .thenReturn(Mono.just(page1));
        when(userContextApi.getUserContexts(eq(userInternalId), any(), eq(1), any()))
            .thenReturn(Mono.just(page2));
        when(accessControlProperties.getUserContextPageSize()).thenReturn(10);

        StepVerifier.create(subject.getUserContextsByUserId(userInternalId))
            .expectNextMatches(serviceAgreements -> serviceAgreements.size() == 11)
            .verifyComplete();

        verify(userContextApi, times(1)).getUserContexts(eq(userInternalId), any(), eq(0), any());
        verify(userContextApi, times(1)).getUserContexts(eq(userInternalId), any(), eq(1), any());
        verify(accessControlProperties).getUserContextPageSize();
    }

    @Test
    void shouldGetAllFunctionGroupPagesWhenLastPageNotFull() {
        String serviceAgreementId = "sa-internal-id";

        var userIdsPage1 = Stream.of("id1", "id2", "id3", "id4", "id5", "id6", "id7", "id8", "id9", "id10", "id11",
                "id12").map(id -> new com.backbase.accesscontrol.serviceagreement.api.service.v1.model.User().userId(id))
            .toList();
        var userIdsPage2 = Stream.of("id13", "id14", "id15", "id16", "id17", "id18", "id19", "id20", "id21",
                "id22", "id23", "id24")
            .map(id -> new com.backbase.accesscontrol.serviceagreement.api.service.v1.model.User().userId(id)).toList();
        var userIdsPage3 = Stream.of("id25", "id26", "id27", "id28", "id29", "id30", "id31", "id32", "id33",
                "id34").map(id -> new com.backbase.accesscontrol.serviceagreement.api.service.v1.model.User().userId(id))
            .toList();

        String page2Cursor = "cursor-2";
        String page3Cursor = "cursor-3";
        String page4Cursor = "cursor-4";

        when(serviceAgreementServiceApi.getServiceAgreementUsers(serviceAgreementId, null, 12))
            .thenReturn(Mono.just(new ServiceAgreementUsers().userIds(userIdsPage1).nextPage(page2Cursor)));
        when(serviceAgreementServiceApi.getServiceAgreementUsers(serviceAgreementId, page2Cursor, 12))
            .thenReturn(Mono.just(new ServiceAgreementUsers().userIds(userIdsPage2).nextPage(page3Cursor)));
        when(serviceAgreementServiceApi.getServiceAgreementUsers(serviceAgreementId, page3Cursor, 12))
            .thenReturn(Mono.just(new ServiceAgreementUsers().userIds(userIdsPage3).nextPage(page4Cursor)));

        StepVerifier.create(subject.fetchAllUsersPages(serviceAgreementId, null, 12))
            .expectNextMatches(userId -> userId.equals("id1"))
            .expectNextMatches(userId -> userId.equals("id2"))
            .expectNextMatches(userId -> userId.equals("id3"))
            .expectNextMatches(userId -> userId.equals("id4"))
            .expectNextMatches(userId -> userId.equals("id5"))
            .expectNextMatches(userId -> userId.equals("id6"))
            .expectNextMatches(userId -> userId.equals("id7"))
            .expectNextMatches(userId -> userId.equals("id8"))
            .expectNextMatches(userId -> userId.equals("id9"))
            .expectNextMatches(userId -> userId.equals("id10"))
            .expectNextMatches(userId -> userId.equals("id11"))
            .expectNextMatches(userId -> userId.equals("id12"))
            .expectNextMatches(userId -> userId.equals("id13"))
            .expectNextMatches(userId -> userId.equals("id14"))
            .expectNextMatches(userId -> userId.equals("id15"))
            .expectNextMatches(userId -> userId.equals("id16"))
            .expectNextMatches(userId -> userId.equals("id17"))
            .expectNextMatches(userId -> userId.equals("id18"))
            .expectNextMatches(userId -> userId.equals("id19"))
            .expectNextMatches(userId -> userId.equals("id20"))
            .expectNextMatches(userId -> userId.equals("id21"))
            .expectNextMatches(userId -> userId.equals("id22"))
            .expectNextMatches(userId -> userId.equals("id23"))
            .expectNextMatches(userId -> userId.equals("id24"))
            .expectNextMatches(userId -> userId.equals("id25"))
            .expectNextMatches(userId -> userId.equals("id26"))
            .expectNextMatches(userId -> userId.equals("id27"))
            .expectNextMatches(userId -> userId.equals("id28"))
            .expectNextMatches(userId -> userId.equals("id29"))
            .expectNextMatches(userId -> userId.equals("id30"))
            .expectNextMatches(userId -> userId.equals("id31"))
            .expectNextMatches(userId -> userId.equals("id32"))
            .expectNextMatches(userId -> userId.equals("id33"))
            .expectNextMatches(userId -> userId.equals("id34"))
            .verifyComplete();

        verify(serviceAgreementServiceApi).getServiceAgreementUsers(serviceAgreementId, null, 12);
        verify(serviceAgreementServiceApi).getServiceAgreementUsers(serviceAgreementId, page2Cursor, 12);
        verify(serviceAgreementServiceApi).getServiceAgreementUsers(serviceAgreementId, page3Cursor, 12);

    }

    @Test
    void shouldGetAllFunctionGroupPagesWhenLastPageFull() {
        String serviceAgreementId = "sa-internal-id";

        var userIdsPage1 = Stream.of("id1", "id2", "id3", "id4", "id5", "id6", "id7", "id8", "id9", "id10", "id11",
                "id12").map(id -> new com.backbase.accesscontrol.serviceagreement.api.service.v1.model.User().userId(id))
            .toList();
        var userIdsPage2 = Stream.of("id13", "id14", "id15", "id16", "id17", "id18", "id19", "id20", "id21",
                "id22", "id23", "id24")
            .map(id -> new com.backbase.accesscontrol.serviceagreement.api.service.v1.model.User().userId(id)).toList();
        var userIdsPage3 = Stream.of("id25", "id26", "id27", "id28", "id29", "id30", "id31", "id32", "id33",
                "id34", "id35", "id36")
            .map(id -> new com.backbase.accesscontrol.serviceagreement.api.service.v1.model.User().userId(id)).toList();

        String page2Cursor = "cursor-2";
        String page3Cursor = "cursor-3";
        String page4Cursor = "cursor-4";

        when(serviceAgreementServiceApi.getServiceAgreementUsers(serviceAgreementId, null, 12))
            .thenReturn(Mono.just(new ServiceAgreementUsers().userIds(userIdsPage1).nextPage(page2Cursor)));
        when(serviceAgreementServiceApi.getServiceAgreementUsers(serviceAgreementId, page2Cursor, 12))
            .thenReturn(Mono.just(new ServiceAgreementUsers().userIds(userIdsPage2).nextPage(page3Cursor)));
        when(serviceAgreementServiceApi.getServiceAgreementUsers(serviceAgreementId, page3Cursor, 12))
            .thenReturn(Mono.just(new ServiceAgreementUsers().userIds(userIdsPage3).nextPage(page4Cursor)));
        when(serviceAgreementServiceApi.getServiceAgreementUsers(serviceAgreementId, page4Cursor, 12))
            .thenReturn(Mono.just(new ServiceAgreementUsers().userIds(List.of()).nextPage(page4Cursor)));

        StepVerifier.create(subject.fetchAllUsersPages(serviceAgreementId, null, 12))
            .expectNextMatches(userId -> userId.equals("id1"))
            .expectNextMatches(userId -> userId.equals("id2"))
            .expectNextMatches(userId -> userId.equals("id3"))
            .expectNextMatches(userId -> userId.equals("id4"))
            .expectNextMatches(userId -> userId.equals("id5"))
            .expectNextMatches(userId -> userId.equals("id6"))
            .expectNextMatches(userId -> userId.equals("id7"))
            .expectNextMatches(userId -> userId.equals("id8"))
            .expectNextMatches(userId -> userId.equals("id9"))
            .expectNextMatches(userId -> userId.equals("id10"))
            .expectNextMatches(userId -> userId.equals("id11"))
            .expectNextMatches(userId -> userId.equals("id12"))
            .expectNextMatches(userId -> userId.equals("id13"))
            .expectNextMatches(userId -> userId.equals("id14"))
            .expectNextMatches(userId -> userId.equals("id15"))
            .expectNextMatches(userId -> userId.equals("id16"))
            .expectNextMatches(userId -> userId.equals("id17"))
            .expectNextMatches(userId -> userId.equals("id18"))
            .expectNextMatches(userId -> userId.equals("id19"))
            .expectNextMatches(userId -> userId.equals("id20"))
            .expectNextMatches(userId -> userId.equals("id21"))
            .expectNextMatches(userId -> userId.equals("id22"))
            .expectNextMatches(userId -> userId.equals("id23"))
            .expectNextMatches(userId -> userId.equals("id24"))
            .expectNextMatches(userId -> userId.equals("id25"))
            .expectNextMatches(userId -> userId.equals("id26"))
            .expectNextMatches(userId -> userId.equals("id27"))
            .expectNextMatches(userId -> userId.equals("id28"))
            .expectNextMatches(userId -> userId.equals("id29"))
            .expectNextMatches(userId -> userId.equals("id30"))
            .expectNextMatches(userId -> userId.equals("id31"))
            .expectNextMatches(userId -> userId.equals("id32"))
            .expectNextMatches(userId -> userId.equals("id33"))
            .expectNextMatches(userId -> userId.equals("id34"))
            .expectNextMatches(userId -> userId.equals("id35"))
            .expectNextMatches(userId -> userId.equals("id36"))
            .verifyComplete();

        verify(serviceAgreementServiceApi).getServiceAgreementUsers(serviceAgreementId, null, 12);
        verify(serviceAgreementServiceApi).getServiceAgreementUsers(serviceAgreementId, page2Cursor, 12);
        verify(serviceAgreementServiceApi).getServiceAgreementUsers(serviceAgreementId, page3Cursor, 12);
        verify(serviceAgreementServiceApi).getServiceAgreementUsers(serviceAgreementId, page4Cursor, 12);

    }

    @Test
    void shouldGetAllDataGroupPagesWhenLastPageNotFull() {
        String serviceAgreementId = "sa-internal-id";
        String dataGroupType = "data-group-type";

        var page1 = Stream.of("id1", "id2", "id3", "id4", "id5", "id6", "id7", "id8", "id9", "id10", "id11",
                "id12").map(id -> new com.backbase.accesscontrol.datagroup.api.service.v1.model.DataGroup().id(id))
            .toList();
        var page2 = Stream.of("id13", "id14", "id15", "id16", "id17", "id18", "id19", "id20", "id21",
                "id22", "id23", "id24")
            .map(id -> new com.backbase.accesscontrol.datagroup.api.service.v1.model.DataGroup().id(id)).toList();
        var page3 = Stream.of("id25", "id26", "id27", "id28", "id29", "id30", "id31", "id32", "id33",
                "id34").map(id -> new com.backbase.accesscontrol.datagroup.api.service.v1.model.DataGroup().id(id))
            .toList();

        String page2Cursor = "cursor-2";
        String page3Cursor = "cursor-3";
        String page4Cursor = "cursor-4";

        when(dataGroupServiceApi.getDataGroups(serviceAgreementId, dataGroupType, true, null, 12))
            .thenReturn(Mono.just(new GetDataGroups().dataGroups(page1).nextPage(page2Cursor)));
        when(dataGroupServiceApi.getDataGroups(serviceAgreementId, dataGroupType, true, page2Cursor, 12))
            .thenReturn(Mono.just(new GetDataGroups().dataGroups(page2).nextPage(page3Cursor)));
        when(dataGroupServiceApi.getDataGroups(serviceAgreementId, dataGroupType, true, page3Cursor, 12))
            .thenReturn(Mono.just(new GetDataGroups().dataGroups(page3).nextPage(page4Cursor)));

        StepVerifier.create(subject.fetchAllDataGroupPages(serviceAgreementId, dataGroupType, null, 12))
            .expectNextMatches(dataGroup -> dataGroup.getId().equals("id1"))
            .expectNextMatches(dataGroup -> dataGroup.getId().equals("id2"))
            .expectNextMatches(dataGroup -> dataGroup.getId().equals("id3"))
            .expectNextMatches(dataGroup -> dataGroup.getId().equals("id4"))
            .expectNextMatches(dataGroup -> dataGroup.getId().equals("id5"))
            .expectNextMatches(dataGroup -> dataGroup.getId().equals("id6"))
            .expectNextMatches(dataGroup -> dataGroup.getId().equals("id7"))
            .expectNextMatches(dataGroup -> dataGroup.getId().equals("id8"))
            .expectNextMatches(dataGroup -> dataGroup.getId().equals("id9"))
            .expectNextMatches(dataGroup -> dataGroup.getId().equals("id10"))
            .expectNextMatches(dataGroup -> dataGroup.getId().equals("id11"))
            .expectNextMatches(dataGroup -> dataGroup.getId().equals("id12"))
            .expectNextMatches(dataGroup -> dataGroup.getId().equals("id13"))
            .expectNextMatches(dataGroup -> dataGroup.getId().equals("id14"))
            .expectNextMatches(dataGroup -> dataGroup.getId().equals("id15"))
            .expectNextMatches(dataGroup -> dataGroup.getId().equals("id16"))
            .expectNextMatches(dataGroup -> dataGroup.getId().equals("id17"))
            .expectNextMatches(dataGroup -> dataGroup.getId().equals("id18"))
            .expectNextMatches(dataGroup -> dataGroup.getId().equals("id19"))
            .expectNextMatches(dataGroup -> dataGroup.getId().equals("id20"))
            .expectNextMatches(dataGroup -> dataGroup.getId().equals("id21"))
            .expectNextMatches(dataGroup -> dataGroup.getId().equals("id22"))
            .expectNextMatches(dataGroup -> dataGroup.getId().equals("id23"))
            .expectNextMatches(dataGroup -> dataGroup.getId().equals("id24"))
            .expectNextMatches(dataGroup -> dataGroup.getId().equals("id25"))
            .expectNextMatches(dataGroup -> dataGroup.getId().equals("id26"))
            .expectNextMatches(dataGroup -> dataGroup.getId().equals("id27"))
            .expectNextMatches(dataGroup -> dataGroup.getId().equals("id28"))
            .expectNextMatches(dataGroup -> dataGroup.getId().equals("id29"))
            .expectNextMatches(dataGroup -> dataGroup.getId().equals("id30"))
            .expectNextMatches(dataGroup -> dataGroup.getId().equals("id31"))
            .expectNextMatches(dataGroup -> dataGroup.getId().equals("id32"))
            .expectNextMatches(dataGroup -> dataGroup.getId().equals("id33"))
            .expectNextMatches(dataGroup -> dataGroup.getId().equals("id34"))
            .verifyComplete();

        verify(dataGroupServiceApi).getDataGroups(serviceAgreementId, dataGroupType, true, null, 12);
        verify(dataGroupServiceApi).getDataGroups(serviceAgreementId, dataGroupType, true, page2Cursor, 12);
        verify(dataGroupServiceApi).getDataGroups(serviceAgreementId, dataGroupType, true, page3Cursor, 12);

    }

    @Test
    void shouldGetAllDataGroupPagesWhenLastPageFull() {
        String serviceAgreementId = "sa-internal-id";
        String dataGroupType = "data-group-type";

        var page1 = Stream.of("id1", "id2", "id3", "id4", "id5", "id6", "id7", "id8", "id9", "id10", "id11",
                "id12").map(id -> new com.backbase.accesscontrol.datagroup.api.service.v1.model.DataGroup().id(id))
            .toList();
        var page2 = Stream.of("id13", "id14", "id15", "id16", "id17", "id18", "id19", "id20", "id21",
                "id22", "id23", "id24")
            .map(id -> new com.backbase.accesscontrol.datagroup.api.service.v1.model.DataGroup().id(id)).toList();
        var page3 = Stream.of("id25", "id26", "id27", "id28", "id29", "id30", "id31", "id32", "id33",
                "id34", "id35", "id36")
            .map(id -> new com.backbase.accesscontrol.datagroup.api.service.v1.model.DataGroup().id(id))
            .toList();
        String page2Cursor = "cursor-2";
        String page3Cursor = "cursor-3";
        String page4Cursor = "cursor-4";

        when(dataGroupServiceApi.getDataGroups(serviceAgreementId, dataGroupType, true, null, 12))
            .thenReturn(Mono.just(new GetDataGroups().dataGroups(page1).nextPage(page2Cursor)));
        when(dataGroupServiceApi.getDataGroups(serviceAgreementId, dataGroupType, true, page2Cursor, 12))
            .thenReturn(Mono.just(new GetDataGroups().dataGroups(page2).nextPage(page3Cursor)));
        when(dataGroupServiceApi.getDataGroups(serviceAgreementId, dataGroupType, true, page3Cursor, 12))
            .thenReturn(Mono.just(new GetDataGroups().dataGroups(page3).nextPage(page4Cursor)));
        when(dataGroupServiceApi.getDataGroups(serviceAgreementId, dataGroupType, true, page4Cursor, 12))
            .thenReturn(Mono.just(new GetDataGroups().dataGroups(List.of()).nextPage(page4Cursor)));

        StepVerifier.create(subject.fetchAllDataGroupPages(serviceAgreementId, dataGroupType, null, 12))
            .expectNextMatches(dataGroup -> dataGroup.getId().equals("id1"))
            .expectNextMatches(dataGroup -> dataGroup.getId().equals("id2"))
            .expectNextMatches(dataGroup -> dataGroup.getId().equals("id3"))
            .expectNextMatches(dataGroup -> dataGroup.getId().equals("id4"))
            .expectNextMatches(dataGroup -> dataGroup.getId().equals("id5"))
            .expectNextMatches(dataGroup -> dataGroup.getId().equals("id6"))
            .expectNextMatches(dataGroup -> dataGroup.getId().equals("id7"))
            .expectNextMatches(dataGroup -> dataGroup.getId().equals("id8"))
            .expectNextMatches(dataGroup -> dataGroup.getId().equals("id9"))
            .expectNextMatches(dataGroup -> dataGroup.getId().equals("id10"))
            .expectNextMatches(dataGroup -> dataGroup.getId().equals("id11"))
            .expectNextMatches(dataGroup -> dataGroup.getId().equals("id12"))
            .expectNextMatches(dataGroup -> dataGroup.getId().equals("id13"))
            .expectNextMatches(dataGroup -> dataGroup.getId().equals("id14"))
            .expectNextMatches(dataGroup -> dataGroup.getId().equals("id15"))
            .expectNextMatches(dataGroup -> dataGroup.getId().equals("id16"))
            .expectNextMatches(dataGroup -> dataGroup.getId().equals("id17"))
            .expectNextMatches(dataGroup -> dataGroup.getId().equals("id18"))
            .expectNextMatches(dataGroup -> dataGroup.getId().equals("id19"))
            .expectNextMatches(dataGroup -> dataGroup.getId().equals("id20"))
            .expectNextMatches(dataGroup -> dataGroup.getId().equals("id21"))
            .expectNextMatches(dataGroup -> dataGroup.getId().equals("id22"))
            .expectNextMatches(dataGroup -> dataGroup.getId().equals("id23"))
            .expectNextMatches(dataGroup -> dataGroup.getId().equals("id24"))
            .expectNextMatches(dataGroup -> dataGroup.getId().equals("id25"))
            .expectNextMatches(dataGroup -> dataGroup.getId().equals("id26"))
            .expectNextMatches(dataGroup -> dataGroup.getId().equals("id27"))
            .expectNextMatches(dataGroup -> dataGroup.getId().equals("id28"))
            .expectNextMatches(dataGroup -> dataGroup.getId().equals("id29"))
            .expectNextMatches(dataGroup -> dataGroup.getId().equals("id30"))
            .expectNextMatches(dataGroup -> dataGroup.getId().equals("id31"))
            .expectNextMatches(dataGroup -> dataGroup.getId().equals("id32"))
            .expectNextMatches(dataGroup -> dataGroup.getId().equals("id33"))
            .expectNextMatches(dataGroup -> dataGroup.getId().equals("id34"))
            .expectNextMatches(dataGroup -> dataGroup.getId().equals("id35"))
            .expectNextMatches(dataGroup -> dataGroup.getId().equals("id36"))
            .verifyComplete();

        verify(dataGroupServiceApi).getDataGroups(serviceAgreementId, dataGroupType, true, null, 12);
        verify(dataGroupServiceApi).getDataGroups(serviceAgreementId, dataGroupType, true, page2Cursor, 12);
        verify(dataGroupServiceApi).getDataGroups(serviceAgreementId, dataGroupType, true, page3Cursor, 12);
        verify(dataGroupServiceApi).getDataGroups(serviceAgreementId, dataGroupType, true, page4Cursor, 12);
    }

    @Test
    void shouldThrowIfAnyDataItemIdEqualsNull() {
        StreamTask streamTask = Mockito.mock(StreamTask.class);

        ServiceAgreement serviceAgreement = new ServiceAgreement();
        BaseProductGroup productGroup = new BaseProductGroup()
            .currentAccounts(List.of(new CurrentAccount().internalId("ca-internal-id")))
            .savingAccounts(List.of(new SavingsAccount().internalId(null)));

        assertThrows(StreamTaskException.class,
            () -> subject.createArrangementDataAccessGroup(serviceAgreement, productGroup,
                streamTask).block());

        verify(dataGroupServiceApi, never()).createDataGroup(any());
    }

    @Test
    void shouldThrowIfCreationError() {
        StreamTask streamTask = Mockito.mock(StreamTask.class);

        ServiceAgreement serviceAgreement = new ServiceAgreement();
        BaseProductGroup productGroup = new BaseProductGroup()
            .currentAccounts(List.of(new CurrentAccount().internalId("ca-internal-id")))
            .savingAccounts(List.of(new SavingsAccount().internalId("saving-internal-id")));

        when(dataGroupServiceApi.createDataGroup(any()))
            .thenReturn(Mono.error(new WebClientResponseException(BAD_REQUEST, "Bad request", null, null, null, null)));

        Mono<BaseProductGroup> arrangementDataAccessGroup = subject.createArrangementDataAccessGroup(serviceAgreement,
            productGroup, streamTask);

        StepVerifier.create(arrangementDataAccessGroup)
            .verifyError(StreamTaskException.class);
    }

    @Test
    void shouldCreateDataGroup() {
        StreamTask streamTask = Mockito.mock(StreamTask.class);

        ServiceAgreement serviceAgreement = new ServiceAgreement().internalId("sa-internal-id");
        BaseProductGroup productGroup = new BaseProductGroup()
            .name("pg-name")
            .description("pg-description")
            .productGroupType(ProductGroupTypeEnum.ARRANGEMENTS)
            .currentAccounts(List.of(new CurrentAccount().internalId("ca-internal-id")))
            .savingAccounts(List.of(new SavingsAccount().internalId("saving-internal-id")));

        when(dataGroupServiceApi.createDataGroup(new DataGroupCreateRequest()
            .serviceAgreementId("sa-internal-id")
            .name("pg-name")
            .description("pg-description")
            .type("ARRANGEMENTS")
            .items(Set.of("ca-internal-id", "saving-internal-id")
            )))
            .thenReturn(Mono.just(
                new com.backbase.accesscontrol.datagroup.api.service.v1.model.ResultId().id("created-dg-id")));

        Mono<BaseProductGroup> arrangementDataAccessGroup = subject.createArrangementDataAccessGroup(serviceAgreement,
            productGroup, streamTask);
        StepVerifier.create(arrangementDataAccessGroup)
            .assertNext(createdProductGroup -> {
                assertEquals("pg-name", createdProductGroup.getName());
                assertEquals("pg-description", createdProductGroup.getDescription());
                assertEquals(ProductGroupTypeEnum.ARRANGEMENTS, createdProductGroup.getProductGroupType());
                assertEquals("created-dg-id", createdProductGroup.getInternalId());
                assertEquals(1, createdProductGroup.getCurrentAccounts().size());
                assertTrue(createdProductGroup.getCurrentAccounts().stream()
                    .anyMatch(item -> item.getInternalId().equals("ca-internal-id")));
                assertEquals(1, createdProductGroup.getSavingAccounts().size());
                assertTrue(createdProductGroup.getSavingAccounts().stream()
                    .anyMatch(item -> item.getInternalId().equals("saving-internal-id")));
            })
            .verifyComplete();
    }

    @Test
    void shouldRemoveUserPermissions() {
        when(assignPermissionsServiceApi.putUserPermissions(any(), any(), any())).thenReturn(Mono.empty());
        subject.removePermissionsForUser("user-id","sa-id").block();
        verify(assignPermissionsServiceApi).putUserPermissions("user-id", "sa-id", List.of());
    }

    @Test
    void shouldGetArrangementInternalIdsForServiceAgreement() {
        when(dataGroupServiceApi.getDataGroups("sa-id", "ARRANGEMENTS", true, null, 1000))
            .thenReturn(Mono.just(new GetDataGroups().dataGroups(List.of(
                new com.backbase.accesscontrol.datagroup.api.service.v1.model.DataGroup()
                    .id("dg-1")
                    .items(Set.of("arr-1", "arr-2")),
                new com.backbase.accesscontrol.datagroup.api.service.v1.model.DataGroup()
                    .id("dg-2")
                    .items(Set.of("arr-3"))
            )).nextPage(null)));

        Flux<String> result = subject.getArrangementInternalIdsForServiceAgreement("sa-id");

        StepVerifier.create(result.collectList())
            .assertNext(ids -> assertEquals(Set.of("arr-1", "arr-2", "arr-3"), new HashSet<>(ids)))
            .verifyComplete();
    }

    @Test
    void shouldGetAssignedPermissions() {
        when(permissionCheckServiceApi.getDataItemPermissions("user-id", "sa-id", "function-name", "resource-name",
            "privilege", null, null))
            .thenReturn(Mono.just(new UserDataItemPermissionsList().dataItems(List.of(
                new UserDataItemPermission().dataItem(new DataItem().id("data-item-1")),
                new UserDataItemPermission().dataItem(new DataItem().id("data-item-2")),
                new UserDataItemPermission().dataItem(new DataItem().id("data-item-3"))
            ))));
        Flux<AssignedPermission> result = subject.getAssignedPermissions(new ServiceAgreement().internalId("sa-id"),
            new User().internalId("user-id"),
            "resource-name", "function-name", "privilege");

        StepVerifier.create(result)
            .expectNextMatches(ap -> ap.getFunctionName().equals("function-name") && ap.getPrivileges().getPrivilege()
                .equals("privilege")
                && ap.getResourceName().equals("resource-name") && ap.getPermittedObjectInternalIds()
                .equals(List.of("data-item-1")))
            .expectNextMatches(ap -> ap.getFunctionName().equals("function-name") && ap.getPrivileges().getPrivilege()
                .equals("privilege")
                && ap.getResourceName().equals("resource-name") && ap.getPermittedObjectInternalIds()
                .equals(List.of("data-item-2")))
            .expectNextMatches(ap -> ap.getFunctionName().equals("function-name") && ap.getPrivileges().getPrivilege()
                .equals("privilege")
                && ap.getResourceName().equals("resource-name") && ap.getPermittedObjectInternalIds()
                .equals(List.of("data-item-3")))
            .verifyComplete();
    }

    @Test
    void shouldGetDataGroupItemIdsByServiceAgreementId() {
        when(dataGroupServiceApi.getDataGroups("sa-id", "ARRANGEMENTS", true, null, 1000))
            .thenReturn(Mono.just(new GetDataGroups().dataGroups(List.of(
                new com.backbase.accesscontrol.datagroup.api.service.v1.model.DataGroup()
                    .id("dg-1")
                    .items(Set.of("arr-1", "arr-2")),
                new com.backbase.accesscontrol.datagroup.api.service.v1.model.DataGroup()
                    .id("dg-2")
                    .items(Set.of("arr-3"))
            )).nextPage(null)));

        Flux<String> result = subject.getDataGroupItemIdsByServiceAgreementId("sa-id");

        StepVerifier.create(result.collectList())
            .assertNext(ids -> assertEquals(Set.of("arr-1", "arr-2", "arr-3"), new HashSet<>(ids)))
            .verifyComplete();
    }

    @Test
    void shouldGetDataGroupItemIdsByExternalServiceAgreementId() {
        when(serviceAgreementIntegrationApi.getServiceAgreementByExternalId("sa-external-id"))
            .thenReturn(Mono.just(new ServiceAgreementDetails().id("sa-id")));
        when(dataGroupServiceApi.getDataGroups("sa-id", "ARRANGEMENTS", true, null, 1000))
            .thenReturn(Mono.just(new GetDataGroups().dataGroups(List.of(
                new com.backbase.accesscontrol.datagroup.api.service.v1.model.DataGroup()
                    .id("dg-1")
                    .items(Set.of("arr-1", "arr-2")),
                new com.backbase.accesscontrol.datagroup.api.service.v1.model.DataGroup()
                    .id("dg-2")
                    .items(Set.of("arr-3"))
            )).nextPage(null)));

        Flux<String> result = subject.getDataGroupItemIdsByExternalServiceAgreementId("sa-external-id", "ARRANGEMENTS");

        StepVerifier.create(result.collectList())
            .assertNext(ids -> assertEquals(Set.of("arr-1", "arr-2", "arr-3"), new HashSet<>(ids)))
            .verifyComplete();
    }

}