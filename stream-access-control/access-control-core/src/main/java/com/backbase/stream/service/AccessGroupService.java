package com.backbase.stream.service;

import static com.backbase.stream.legalentity.model.ServiceAgreementUserAction.ActionEnum.ADD;
import static com.backbase.stream.legalentity.model.ServiceAgreementUserAction.ActionEnum.REMOVE;
import static com.backbase.stream.product.utils.StreamUtils.nullableCollectionToStream;

import com.backbase.accesscontrol.assignpermissions.api.integration.v1.model.AssignUserPermissionsBatch;
import com.backbase.accesscontrol.assignpermissions.api.service.v1.AssignPermissionsApi;
import com.backbase.accesscontrol.assignpermissions.api.service.v1.model.UserPermissionItem;
import com.backbase.accesscontrol.assignpermissions.api.service.v1.model.UserPermissions;
import com.backbase.accesscontrol.datagroup.api.integration.v1.model.Action;
import com.backbase.accesscontrol.datagroup.api.integration.v1.model.DataGroupNameIdentifier;
import com.backbase.accesscontrol.datagroup.api.integration.v1.model.DataItemBatchUpdate;
import com.backbase.accesscontrol.datagroup.api.service.v1.DataGroupApi;
import com.backbase.accesscontrol.datagroup.api.service.v1.model.BulkSearchDataGroupsRequestBody;
import com.backbase.accesscontrol.datagroup.api.service.v1.model.DataGroup;
import com.backbase.accesscontrol.datagroup.api.service.v1.model.DataGroupCreateRequest;
import com.backbase.accesscontrol.datagroup.api.service.v1.model.DataGroupUpdateRequest;
import com.backbase.accesscontrol.datagroup.api.service.v1.model.GetDataGroups;
import com.backbase.accesscontrol.functiongroup.api.integration.v1.model.BatchResponseItemExtended;
import com.backbase.accesscontrol.functiongroup.api.integration.v1.model.BatchResponseItemExtended.StatusEnum;
import com.backbase.accesscontrol.functiongroup.api.integration.v1.model.FunctionGroupBatchPutItem;
import com.backbase.accesscontrol.functiongroup.api.integration.v1.model.FunctionGroupIngest;
import com.backbase.accesscontrol.functiongroup.api.integration.v1.model.FunctionGroupNameIdentifier;
import com.backbase.accesscontrol.functiongroup.api.integration.v1.model.FunctionGroupUpdate;
import com.backbase.accesscontrol.functiongroup.api.service.v1.FunctionGroupApi;
import com.backbase.accesscontrol.functiongroup.api.service.v1.model.FunctionGroupCreateRequest;
import com.backbase.accesscontrol.functiongroup.api.service.v1.model.FunctionGroupItem;
import com.backbase.accesscontrol.functiongroup.api.service.v1.model.GetFunctionGroups;
import com.backbase.accesscontrol.functiongroup.api.service.v1.model.Permission;
import com.backbase.accesscontrol.permissioncheck.api.service.v1.PermissionCheckApi;
import com.backbase.accesscontrol.permissioncheck.api.service.v1.model.UserDataItemPermissionsList;
import com.backbase.accesscontrol.serviceagreement.api.integration.v1.model.ServiceAgreementAdmin;
import com.backbase.accesscontrol.serviceagreement.api.integration.v1.model.ServiceAgreementAdminsBatchUpdateRequest;
import com.backbase.accesscontrol.serviceagreement.api.integration.v1.model.ServiceAgreementCreateRequest;
import com.backbase.accesscontrol.serviceagreement.api.integration.v1.model.ServiceAgreementUserExternal;
import com.backbase.accesscontrol.serviceagreement.api.integration.v1.model.ServiceAgreementUsersBatchUpdateRequest;
import com.backbase.accesscontrol.serviceagreement.api.integration.v1.model.StatusCode;
import com.backbase.accesscontrol.serviceagreement.api.integration.v1.model.UpdateParticipantItem;
import com.backbase.accesscontrol.serviceagreement.api.service.v1.ServiceAgreementApi;
import com.backbase.accesscontrol.serviceagreement.api.service.v1.model.Admin;
import com.backbase.accesscontrol.serviceagreement.api.service.v1.model.Participant;
import com.backbase.accesscontrol.serviceagreement.api.service.v1.model.ServiceAgreementParticipants;
import com.backbase.accesscontrol.serviceagreement.api.service.v1.model.ServiceAgreementUpdateRequest;
import com.backbase.accesscontrol.usercontext.api.service.v1.UserContextApi;
import com.backbase.dbs.arrangement.api.service.v3.ArrangementsApi;
import com.backbase.dbs.arrangement.api.service.v3.model.ArrangementItem;
import com.backbase.dbs.arrangement.api.service.v3.model.ArrangementSearchesListResponse;
import com.backbase.dbs.arrangement.api.service.v3.model.ArrangementsSearchesPostRequest;
import com.backbase.dbs.user.api.service.v2.UserManagementApi;
import com.backbase.dbs.user.api.service.v2.model.GetUser;
import com.backbase.stream.configuration.AccessControlConfigurationProperties;
import com.backbase.stream.configuration.DeletionProperties;
import com.backbase.stream.configuration.DeletionProperties.FunctionGroupItemType;
import com.backbase.stream.legalentity.model.AssignedPermission;
import com.backbase.stream.legalentity.model.BaseProductGroup;
import com.backbase.stream.legalentity.model.BusinessFunction;
import com.backbase.stream.legalentity.model.BusinessFunctionGroup;
import com.backbase.stream.legalentity.model.BusinessFunctionGroup.TypeEnum;
import com.backbase.stream.legalentity.model.CustomDataGroupItem;
import com.backbase.stream.legalentity.model.JobProfileUser;
import com.backbase.stream.legalentity.model.JobRole;
import com.backbase.stream.legalentity.model.LegalEntity;
import com.backbase.stream.legalentity.model.LegalEntityParticipant;
import com.backbase.stream.legalentity.model.Privilege;
import com.backbase.stream.legalentity.model.ProductGroup;
import com.backbase.stream.legalentity.model.ServiceAgreement;
import com.backbase.stream.legalentity.model.ServiceAgreementUserAction;
import com.backbase.stream.legalentity.model.ServiceAgreementV2;
import com.backbase.stream.legalentity.model.User;
import com.backbase.stream.mapper.AccessGroupMapper;
import com.backbase.stream.mapper.ParticipantMapper;
import com.backbase.stream.product.task.BatchProductGroupTask;
import com.backbase.stream.product.task.ProductGroupTask;
import com.backbase.stream.product.utils.StreamUtils;
import com.backbase.stream.utils.BatchResponseUtils;
import com.backbase.stream.utils.FunctionGroupUtils;
import com.backbase.stream.worker.exception.StreamTaskException;
import com.backbase.stream.worker.model.StreamTask;
import jakarta.validation.constraints.NotNull;
import java.text.MessageFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.experimental.Accessors;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.ObjectUtils;
import org.mapstruct.factory.Mappers;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import org.springframework.web.reactive.function.client.WebClientResponseException.NotFound;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Access Group Service provide access to Access Control, Data Groups and Function Groups from a single service.
 */
@Slf4j
@RequiredArgsConstructor
public class AccessGroupService {

    public static final String CREATE_ACCESS_GROUP = "create-access-group";
    private static final String SERVICE_AGREEMENT = "service-agreement";
    public static final String ACCESS_GROUP = "access-group";
    public static final String REJECTED = "rejected";
    public static final String CREATED = "created";
    public static final String FUNCTION_GROUP = "function-group";
    public static final String JOB_ROLE = "job-role";
    public static final String SETUP_FUNCTION_GROUP = "setup-function-group";
    public static final String SETUP_JOB_ROLE = "setup-job-role";
    private static final String FAILED = "failed";
    /**
     * Error access-control returns, in a {@code 400} batch item, when a user already has a permission assignment
     * waiting for approval in the service agreement.
     */
    static final String PENDING_PERMISSION_ASSIGNMENT = "There is already pending permission assignment";

    @NonNull
    private final UserManagementApi usersApi;
    @NonNull
    private final ArrangementsApi arrangementsApiService;
    @NonNull
    private final BatchResponseUtils batchResponseUtils;
    @NonNull
    private final DeletionProperties deletionProperties;
    @NonNull
    private final AccessControlConfigurationProperties accessControlProperties;
    @NonNull
    private final PermissionCheckApi permissionCheckServiceApi;
    @NonNull
    private final DataGroupApi dataGroupServiceApi;
    @NonNull
    private final com.backbase.accesscontrol.datagroup.api.integration.v1.DataGroupApi dataGroupIntegrationApi;
    @NonNull
    private final FunctionGroupApi functionGroupServiceApi;
    @NonNull
    private final com.backbase.accesscontrol.functiongroup.api.integration.v1.FunctionGroupApi functionGroupIntegrationApi;
    @NonNull
    private final ServiceAgreementApi serviceAgreementServiceApi;
    @NonNull
    private final com.backbase.accesscontrol.serviceagreement.api.integration.v1.ServiceAgreementApi serviceAgreementIntegrationApi;
    @NonNull
    private final AssignPermissionsApi assignPermissionsServiceApi;
    @NonNull
    private final com.backbase.accesscontrol.assignpermissions.api.integration.v1.AssignPermissionsApi assignPermissionsIntegrationApi;
    @NonNull
    private final UserContextApi userContextApi;

    private final AccessGroupMapper accessGroupMapper = Mappers.getMapper(AccessGroupMapper.class);

    private final ParticipantMapper participantMapper = Mappers.getMapper(ParticipantMapper.class);

    /**
     * Create Service Agreement.
     *
     * @param streamTask       The task invoking the call
     * @param serviceAgreement Service Agreement
     * @return Created Service Agreement
     */
    public Mono<ServiceAgreement> createServiceAgreement(StreamTask streamTask, ServiceAgreement serviceAgreement) {
        ServiceAgreementCreateRequest servicesAgreementIngest = accessGroupMapper.map(serviceAgreement);
        return serviceAgreementIntegrationApi.ingestServiceAgreement(servicesAgreementIngest)
            .onErrorResume(WebClientResponseException.class, throwable -> {
                streamTask.error(SERVICE_AGREEMENT, "create", "failed", serviceAgreement.getExternalId(),
                    "", throwable, throwable.getResponseBodyAsString(), "Failed to create Service Agreement");
                return Mono.error(new StreamTaskException(streamTask, throwable, "Failed to create Service Agreement"));
            })
            .zipWith(Mono.just(serviceAgreement), storeIdInServiceAgreement());
    }

    /**
     * Get Service Agreement by external ID.
     *
     * @param externalId External Service Agreement ID
     * @return Service Agreement
     */
    public Mono<ServiceAgreement> getServiceAgreementByExternalId(String externalId) {
        log.info("setting up getting Service Agreement with external Id: {} flow", externalId);
        return serviceAgreementIntegrationApi.getServiceAgreementByExternalId(externalId)
            .doOnNext(serviceAgreementItem -> log
                .info("Service Agreement: {} found", serviceAgreementItem.getExternalId()))
            .onErrorResume(WebClientResponseException.NotFound.class, throwable -> {
                log.info("Service Agreement with external Id {} not found. Request:[{}] {}  Response: {}",
                    externalId, throwable.getRequest().getMethod(), throwable.getRequest().getURI(),
                    throwable.getResponseBodyAsString());
                return Mono.empty();
            })
            .map(accessGroupMapper::toStream);
    }

    /**
     * @param streamTask
     * @param serviceAgreement
     * @return Service Agreement
     */
    public Mono<ServiceAgreement> updateServiceAgreementItem(StreamTask streamTask, ServiceAgreement serviceAgreement) {
        log.info("Updating Service Agreement with external Id: {}", serviceAgreement.getExternalId());
        ServiceAgreementUpdateRequest serviceAgreementPut = accessGroupMapper.toPresentationPut(serviceAgreement);
        return serviceAgreementServiceApi.putServiceAgreement(serviceAgreement.getInternalId(), serviceAgreementPut)
            .onErrorResume(WebClientResponseException.class, throwable -> {
                log.error(SERVICE_AGREEMENT, "update", "failed", serviceAgreement.getExternalId(),
                    "", throwable, throwable.getResponseBodyAsString(), "Failed to update Service Agreement");
                return Mono.error(new StreamTaskException(streamTask, throwable, "Failed to update Service Agreement"));
            })
            .thenReturn(serviceAgreement);
    }

    /**
     * Update Service Agreement.
     *
     * @param streamTask          Stream task
     * @param serviceAgreement    Service agreement
     * @param regularUsersActions Service Agreement regular users actions
     * @return Service Agreement
     */
    public Mono<ServiceAgreement> updateServiceAgreementAssociations(StreamTask streamTask,
        ServiceAgreement serviceAgreement, List<ServiceAgreementUserAction> regularUsersActions) {
        log.info("setting up Service Agreement with external Id: {}, associations update flow",
            serviceAgreement.getExternalId());

        Mono<Map<LegalEntityParticipant.ActionEnum, Mono<ServiceAgreement>>> updateParticipantsByActionMono =
            updateParticipants(streamTask, serviceAgreement);
        return updateParticipantsByActionMono.flatMap(updateParticipantsByAction ->
            updateParticipantsByAction.get(LegalEntityParticipant.ActionEnum.ADD)
                .then(updateServiceAgreementRegularUsers(streamTask, serviceAgreement, regularUsersActions))
                .then(updateParticipantsByAction.get(LegalEntityParticipant.ActionEnum.REMOVE))
        );
    }

    /**
     * Update regular users of service agreement.
     *
     * @param streamTask       Stream task
     * @param serviceAgreement Service agreement
     * @param actions          Service Agreement regular users actions
     * @return Service Agreement
     */
    public Mono<ServiceAgreement> updateServiceAgreementRegularUsers(StreamTask streamTask,
        ServiceAgreement serviceAgreement,
        List<ServiceAgreementUserAction> actions) {
        if (CollectionUtils.isEmpty(actions)) {
            return Mono.just(serviceAgreement);
        }

        log.debug("setting up Service Agreement's regular users association flow.");

        return enrichUsersWithInternalUserId(streamTask, actions.stream()
            .map(ServiceAgreementUserAction::getUserProfile).map(JobProfileUser::getUser)
            .collect(Collectors.toList()))
            .flatMap(task -> getServiceAgreementUsers(serviceAgreement))
            .flatMapMany(existingUsers -> {

                Set<String> existingUsersSet = new HashSet<>(existingUsers);

                Predicate<ServiceAgreementUserAction> existing = ac ->
                    ac.getUserProfile().getUser().getInternalId() != null
                        && existingUsersSet.contains(ac.getUserProfile().getUser().getInternalId());

                Predicate<ServiceAgreementUserAction> notExistingToAdd = existing.negate()
                    .and(ac -> ac.getAction() == ADD);

                Predicate<ServiceAgreementUserAction> existingToRemove = existing
                    .and(ac -> ac.getAction() == REMOVE);

                List<ServiceAgreementUserAction> toAffect = actions.stream()
                    .filter(notExistingToAdd.or(existingToRemove))
                    .collect(Collectors.toList());

                List<ServiceAgreementUsersBatchUpdateRequest> actionsGroups =
                    buildServiceAgreementUserActionGroups(serviceAgreement, toAffect);

                log.debug("associating users to service agreement {}, request: {}", serviceAgreement.getExternalId(),
                    Arrays.toString(actionsGroups.toArray()));

                return Flux.fromIterable(actionsGroups);
            })
            .flatMap(actionGroup -> {
                log.info("Update regular users of Service Agreement with external Id: {}",
                    serviceAgreement.getExternalId());
                return serviceAgreementIntegrationApi.batchUpdateServiceAgreementUsers(actionGroup)
                    .onErrorResume(WebClientResponseException.class,
                        e -> Mono.error(new StreamTaskException(streamTask, e,
                            MessageFormat
                                .format("Failed to update user for Service Agreement with external id: {0}",
                                    serviceAgreement.getExternalId()))))
                    .collectList();
            })
            .collectList()
            .flatMap(lists -> Mono.just(lists.stream().flatMap(List::stream).collect(Collectors.toList())))
            .flatMap(list -> {
                list.stream().filter(r -> r.getStatus() != StatusCode.HTTP_STATUS_OK).forEach(r -> {
                    String errorMessage = "error associating user to Service Agreement" + r.toString();
                    log.error(errorMessage);
                    streamTask.error(SERVICE_AGREEMENT, "update-regular-users", "failed",
                        serviceAgreement.getExternalId(), serviceAgreement.getInternalId(), errorMessage);
                    streamTask.setState(StreamTask.State.FAILED);
                });
                if (streamTask.isFailed()) {
                    return Mono.error(
                        new StreamTaskException(streamTask, "failed to associate regular users to Service Agreement"));
                }
                return Mono.just(serviceAgreement);
            });
    }

    private <T extends StreamTask> Mono<T> enrichUsersWithInternalUserId(T task, List<User> users) {
        List<User> usersMissingInternalId = users.stream().filter(u -> u.getInternalId() == null)
            .collect(Collectors.toList());
        return Flux.fromIterable(usersMissingInternalId)
            .flatMap(u -> getUserByExternalId(u.getExternalId(), true).doOnNext(gu -> u.setInternalId(gu.getId())))
            .collectList()
            .thenReturn(task);
    }

    private Mono<List<String>> getServiceAgreementUsers(ServiceAgreement serviceAgreement) {
        return fetchAllUsersPages(serviceAgreement.getInternalId(), null, 1000)
            .onErrorResume(WebClientResponseException.NotFound.class, e -> {
                log.info("users not found");
                return Flux.just();
            })
            .collectList();
    }

    public Flux<String> fetchAllUsersPages(String serviceAgreementInternalId, String cursor, int size) {
        return serviceAgreementServiceApi.getServiceAgreementUsers(serviceAgreementInternalId, cursor, size)
            .expand(response -> {
                if (response.getUserIds().isEmpty() || response.getUserIds().size() < size) {
                    return Mono.empty();
                } else {
                    return serviceAgreementServiceApi.getServiceAgreementUsers(serviceAgreementInternalId,
                        response.getNextPage(), size);
                }
            })
            .flatMap(response -> Flux.fromIterable(response.getUserIds().stream().map(
                com.backbase.accesscontrol.serviceagreement.api.service.v1.model.User::getUserId).toList()));
    }

    @NotNull
    private List<ServiceAgreementUsersBatchUpdateRequest> buildServiceAgreementUserActionGroups(
        ServiceAgreement serviceAgreement, List<ServiceAgreementUserAction> actions) {
        return actions.stream()
            .filter(saUa -> saUa.getAction() != null)
            .collect(Collectors.groupingBy(ServiceAgreementUserAction::getAction))
            .entrySet().stream().map(actionGroup ->
                new ServiceAgreementUsersBatchUpdateRequest()
                    .action(com.backbase.accesscontrol.serviceagreement.api.integration.v1.model.Action.valueOf(
                        actionGroup.getKey().getValue()))
                    .users(actionGroup.getValue().stream().map(ServiceAgreementUserAction::getUserProfile)
                        .map(JobProfileUser::getUser).map(User::getExternalId)
                        .map(id -> new ServiceAgreementUserExternal()
                            .externalServiceAgreementId(serviceAgreement.getExternalId())
                            .externalUserId(id)).collect(Collectors.toList())))
            .collect(Collectors.toList());
    }

    /**
     * Update Service Agreement's participants.
     *
     * @param streamTask       Stream task
     * @param serviceAgreement Service agreement
     * @return Service Agreement
     */
    public Mono<Map<LegalEntityParticipant.ActionEnum, Mono<ServiceAgreement>>> updateParticipants(
        StreamTask streamTask, ServiceAgreement serviceAgreement) {

        Map<LegalEntityParticipant.ActionEnum, Mono<ServiceAgreement>> monoMap =
            new EnumMap<>(LegalEntityParticipant.ActionEnum.class);
        if (CollectionUtils.isEmpty(serviceAgreement.getParticipants())) {
            monoMap.put(LegalEntityParticipant.ActionEnum.REMOVE, Mono.just(serviceAgreement));
            monoMap.put(LegalEntityParticipant.ActionEnum.ADD, Mono.just(serviceAgreement));
            return Mono.just(monoMap);
        }
        serviceAgreement.getParticipants().forEach(p -> {
            if (p.getAction() == null) {
                p.setAction(LegalEntityParticipant.ActionEnum.ADD);
            }
        });

        return Mono.fromCallable(() -> {
                log.info("Updating participants of Service Agreement with external Id: {}",
                    serviceAgreement.getExternalId());
                return serviceAgreement;
            })
            .flatMap(sa -> getServiceAgreementParticipants(streamTask, serviceAgreement)
                .collectMap(Participant::getExternalId, Function.identity()))
            .flatMap(existingMap -> {

                log.debug("existing participants:" + Arrays.asList(existingMap.values().toArray()));

                List<LegalEntityParticipant> toRemove = serviceAgreement.getParticipants().stream()
                    .filter(p -> existingMap.get(p.getExternalId()) != null
                        && p.getAction() == LegalEntityParticipant.ActionEnum.REMOVE)
                    .toList();

                List<LegalEntityParticipant> toAdd = serviceAgreement.getParticipants().stream()
                    .filter(p -> existingMap.get(p.getExternalId()) == null
                        && p.getAction() == LegalEntityParticipant.ActionEnum.ADD)
                    .toList();

                List<UpdateParticipantItem> removeRequest = toRemove.stream()
                    .map(participant -> participantMapper.toPresentation(participant, serviceAgreement.getExternalId()))
                    .collect(Collectors.toList());

                List<UpdateParticipantItem> addRequest = toAdd.stream()
                    .map(participant -> participantMapper.toPresentation(participant, serviceAgreement.getExternalId()))
                    .collect(Collectors.toList());

                monoMap.put(LegalEntityParticipant.ActionEnum.ADD, putServiceAgreementParticipants(streamTask,
                    serviceAgreement, addRequest));
                monoMap.put(LegalEntityParticipant.ActionEnum.REMOVE, putServiceAgreementParticipants(streamTask,
                    serviceAgreement, removeRequest));

                return Mono.just(monoMap);
            });
    }

    public Flux<Participant> getServiceAgreementParticipants(StreamTask streamTask, ServiceAgreement serviceAgreement) {
        return serviceAgreementServiceApi.getServiceAgreementParticipants(serviceAgreement.getInternalId())
            .onErrorResume(WebClientResponseException.NotFound.class, e -> Mono.empty())
            .onErrorResume(WebClientResponseException.class, e -> {
                streamTask.error("participant", "update-participant", "failed",
                    serviceAgreement.getExternalId(), serviceAgreement.getInternalId(), e, e.getMessage(),
                    "error retrieving participants for Service Agreement %s", serviceAgreement.getExternalId());
                return Mono.error(new StreamTaskException(streamTask, MessageFormat
                    .format("error retrieving participants for Service Agreement {0}",
                        serviceAgreement.getExternalId())));
            })
            .map(ServiceAgreementParticipants::getParticipants)
            .flatMapMany(Flux::fromIterable);
    }

    private Mono<ServiceAgreement> putServiceAgreementParticipants(StreamTask streamTask,
        ServiceAgreement serviceAgreement, List<UpdateParticipantItem> request) {
        if (CollectionUtils.isEmpty(request)) {
            return Mono.just(serviceAgreement);
        }

        log.debug("updating participants: " + request);

        return serviceAgreementIntegrationApi.batchUpdateParticipants(request)
            .onErrorResume(WebClientResponseException.class, e -> {
                streamTask.error("participant", "update-participants", "failed",
                    serviceAgreement.getExternalId(), serviceAgreement.getInternalId(), e, e.getResponseBodyAsString(),
                    "Failed to update participants");
                return Mono.error(new StreamTaskException(streamTask, e,
                    MessageFormat
                        .format("Failed to update participants for Service Agreement with external id: {0}",
                            serviceAgreement.getExternalId())));
            })
            .collectList()
            .flatMap(resultList -> {
                resultList.stream().forEach(r -> {
                    if (r.getStatus() != StatusCode.HTTP_STATUS_OK) {
                        streamTask.error("participant", "update-participant", "failed", r.getResourceId(),
                            null, "Error updating Participant %s for Service Agreement: %s", r.getResourceId(),
                            serviceAgreement.getExternalId());
                        log.error("Error updating Participant {} for Service Agreement: {}", r.getResourceId(),
                            serviceAgreement.getExternalId());
                        streamTask.setState(StreamTask.State.FAILED);
                    }
                });
                if (streamTask.isFailed()) {
                    return Mono.error(new StreamTaskException(streamTask, "Failed to update participant"));
                }
                return Mono.just(serviceAgreement);
            });
    }

    /**
     * Retrieve user by external id.
     *
     * @param externalId         user external id
     * @param skipHierarchyCheck skip hierarchy check
     * @return User
     */
    public Mono<GetUser> getUserByExternalId(String externalId, boolean skipHierarchyCheck) {
        return usersApi.getUserByExternalId(externalId, skipHierarchyCheck)
            .onErrorResume(WebClientResponseException.NotFound.class, e -> Mono.empty());
    }

    private BiFunction<com.backbase.accesscontrol.serviceagreement.api.integration.v1.model.ResultId, ServiceAgreement, ServiceAgreement> storeIdInServiceAgreement() {
        return (idItem, serviceAgreement1) -> {
            serviceAgreement1.setInternalId(idItem.getId());
            log.info("Created Service Agreement: {} with id: {}", serviceAgreement1.getName(), idItem.getId());
            return serviceAgreement1;
        };
    }

    public Mono<LegalEntity> setAdministrators(LegalEntity legalEntity) {

        List<ServiceAgreementAdmin> userPairs = legalEntity.getAdministrators().stream().map(user -> {
            ServiceAgreementAdmin usersItem = new ServiceAgreementAdmin();
            usersItem.setExternalServiceAgreementId(legalEntity.getMasterServiceAgreement().getExternalId());
            usersItem.setExternalUserId(user.getExternalId());
            return usersItem;
        }).collect(Collectors.toList());

        ServiceAgreementAdminsBatchUpdateRequest presentationServiceAgreementUsersBatchUpdate = new ServiceAgreementAdminsBatchUpdateRequest();
        presentationServiceAgreementUsersBatchUpdate.users(userPairs);
        presentationServiceAgreementUsersBatchUpdate.setAction(
            com.backbase.accesscontrol.serviceagreement.api.integration.v1.model.Action.ADD);

        return serviceAgreementIntegrationApi.batchUpdateServiceAgreementAdmins(
                presentationServiceAgreementUsersBatchUpdate)
            .doOnError(WebClientResponseException.BadRequest.class, this::handleError)
            .collectList()
            .map(batchResponseItemExtendeds -> {
                log.info("Setup Bank Admins: {}", batchResponseItemExtendeds);
                return legalEntity;
            });
    }

    /**
     * Assign permissions between user, business function groups and product groups for a Service Agreement.
     *
     * @param streamTask     Stream Task
     * @param jobProfileUser The user and business functions to assign permissions for
     * @return An approval status if approvals is enabled or an empty mojo on completion.
     */
    public Mono<JobProfileUser> assignPermissions(ProductGroupTask streamTask, JobProfileUser jobProfileUser) {
        streamTask.info(ACCESS_GROUP, "assign-product-permissions", "", streamTask.getProductGroup().getName(), null,
            "Assigning permissions for Data Group for: %s and Service Agreement: %s", streamTask.getData().getName(),
            streamTask.getData().getServiceAgreement().getExternalId());

        ProductGroup productGroup = streamTask.getData();
        ServiceAgreement serviceAgreement = productGroup.getServiceAgreement();

        List<UserPermissionItem> functionGroups = functionGroupsWithDataGroup(jobProfileUser, productGroup);

        return assignPermissions(streamTask, serviceAgreement, jobProfileUser, functionGroups);
    }

    /**
     * Assign permissions between user, business function groups for a Service Agreement.
     *
     * @param streamTask     Stream Task
     * @param jobProfileUser The user and business functions to assign permissions for
     * @return An approval status if approvals is enabled or an empty mojo on completion.
     */
    public Mono<JobProfileUser> assignPermissions(StreamTask streamTask, ServiceAgreement serviceAgreement,
        JobProfileUser jobProfileUser, List<UserPermissionItem> functionGroups) {

        streamTask.info(ACCESS_GROUP, "assign-permissions", "",
            streamTask.getName(), null,
            "Assigning permissions for Service Agreement: %s", serviceAgreement.getExternalId());

        String serviceAgreementId = serviceAgreement.getInternalId();
        String userId = jobProfileUser.getUser().getInternalId();

        return assignPermissionsServiceApi.putUserPermissions(userId, serviceAgreementId, functionGroups)
            .onErrorResume(WebClientResponseException.class, e -> {
                streamTask.error(ACCESS_GROUP, "assign-permissions", "failed", serviceAgreement.getExternalId(),
                    serviceAgreementId, e, e.getResponseBodyAsString(), "Failed to to assign permissions");
                return Mono.error(new StreamTaskException(streamTask, e,
                    "Failed to Assign permissions: " + e.getResponseBodyAsString()));
            })
            .then(Mono.just(jobProfileUser));
    }

    public Mono<BatchProductGroupTask> assignPermissionsBatch(BatchProductGroupTask task,
        Map<User, Map<BusinessFunctionGroup, List<BaseProductGroup>>> usersPermissions) {

        List<UserWithPermissions> request = usersPermissions.keySet().stream()
            .map(user -> new UserWithPermissions(
                user, task.getData().getServiceAgreement(),
                usersPermissions.get(user).keySet().stream()
                    .map(bfg -> new UserAssignedFunctionGroup()
                        .setFunctionGroupId(bfg.getId())
                        .setFunctionGroupName(bfg.getName())
                        .setServiceAgreementId(bfg.getServiceAgreementId())
                        .setDataGroups(usersPermissions.get(user).get(bfg).stream()
                            .map(baseProductGroup -> new UserAssignedDataGroup()
                                .setDataGroupId(baseProductGroup.getInternalId())
                                .setDataGroupName(baseProductGroup.getName())
                                .setDataGroupType(baseProductGroup.getProductGroupType().toString())
                                //a data group cannot be assigned across service agreements
                                .setServiceAgreementExternalId(task.getData().getServiceAgreement().getExternalId()))
                            .collect(Collectors.toList())))
                    .collect(Collectors.toList())))
            .collect(Collectors.toList());

        return Mono.just(request)
            .flatMap(userPermissionsRequest -> {
                if (task.getIngestionMode().isFunctionGroupsReplaceEnabled()) {
                    task.info(ACCESS_GROUP, "assign-permissions", "", "", null,
                        "Replacing assigned permissions for users: %s with: %s",
                        prettyPrintExternalIds(userPermissionsRequest),
                        prettyPrintDataGroups(userPermissionsRequest));
                    return Flux.fromIterable(userPermissionsRequest)
                        .flatMap(permissions -> enrichUserPermissions(task, permissions))
                        .collectList();
                }

                return getAssociatedSystemFunctionsIds(task)
                    .flatMap(systemFunctionGroupIds -> mergeUserPermissions(task, request, systemFunctionGroupIds))
                    .map(userPermissionsList -> {
                        log.info("Updated assigned permissions for users: {} with: {}",
                            prettyPrintExternalIds(userPermissionsList), prettyPrintDataGroups(userPermissionsList));
                        return userPermissionsList;
                    });
            })
            .flatMap(userPermissionsList -> {
                task.info(ACCESS_GROUP, "assign-permissions", task.getName(), null, task.getId(),
                    "Assigning permissions: %s",
                    userPermissionsList.stream().map(this::prettyPrintUserAssignedPermissions)
                        .collect(Collectors.joining(",")));
                return Flux.fromIterable(partitionList(map(userPermissionsList), 1000))
                    .flatMap(assignPermissionsIntegrationApi::batchUpdateUserPermissions)
                    .filter(r -> !skipPendingPermissionAssignment(task, r))
                    .map(r -> batchResponseUtils.checkBatchResponseItem(r, "Permissions Update",
                        r.getStatus().toString(), r.getResourceId(), r.getErrors()))
                    .doOnNext(
                        r -> task.info(ACCESS_GROUP, "assign-permissions", r.getExternalServiceAgreementId(), null,
                            "Assigned permissions for: %s and Service Agreement: %s", r.getResourceId(),
                            r.getExternalServiceAgreementId()))
                    .onErrorResume(WebClientResponseException.class, e -> {
                        task.error(ACCESS_GROUP, "assign-permissions", "failed",
                            task.getData().getServiceAgreement().getExternalId(),
                            task.getData().getServiceAgreement().getInternalId(), e, e.getResponseBodyAsString(),
                            "Failed to execute Batch Permissions assignment request.");
                        return Mono.error(new StreamTaskException(task, e,
                            "Failed  to assign permissions: " + e.getResponseBodyAsString()));
                    })
                    .collectList();
            })
            .thenReturn(task);
    }

    /**
     * Access-control refuses to assign permissions to a user who already has a permission assignment waiting for
     * approval in the same service agreement. That user cannot be updated until the approval is approved or rejected,
     * so, when {@code backbase.stream.access.control.skip-pending-approvals} is on, the item is skipped with a warning
     * instead of failing the whole ingestion. The other users in the batch are not affected.
     *
     * @return {@code true} if skipping is on and the item was refused only because of a pending permission
     *     assignment.
     */
    private boolean skipPendingPermissionAssignment(BatchProductGroupTask task,
        com.backbase.accesscontrol.assignpermissions.api.integration.v1.model.BatchResponseItemExtended item) {
        boolean pending = accessControlProperties.isSkipPendingApprovals()
            && item.getStatus()
            == com.backbase.accesscontrol.assignpermissions.api.integration.v1.model.BatchResponseItemExtended.StatusEnum.HTTP_STATUS_BAD_REQUEST
            && item.getErrors() != null
            && item.getErrors().stream()
                .anyMatch(error -> error != null && error.contains(PENDING_PERMISSION_ASSIGNMENT));
        if (pending) {
            log.warn("Permissions for user {} in service agreement {} were NOT assigned: a permission assignment for "
                    + "this user is already waiting for approval in access-control. Approve or reject it, then ingest "
                    + "again to apply the permissions. Errors: {}",
                item.getResourceId(), item.getExternalServiceAgreementId(), item.getErrors());
            task.warn(ACCESS_GROUP, "assign-permissions", "skipped", item.getExternalServiceAgreementId(), null,
                "Permissions for user %s in service agreement %s not assigned: a permission assignment is waiting "
                    + "for approval", item.getResourceId(), item.getExternalServiceAgreementId());
        }
        return pending;
    }

    private List<AssignUserPermissionsBatch> map(List<UserWithPermissions> userPermissionsList) {
        return userPermissionsList.stream().map(
            userWithPermissions -> new AssignUserPermissionsBatch()
                .externalServiceAgreementId(userWithPermissions.getServiceAgreement().getExternalId())
                .externalUserId(userWithPermissions.getUser().getExternalId())
                .permissions(userWithPermissions.getPermissionItems().stream().map(
                    upi -> new com.backbase.accesscontrol.assignpermissions.api.integration.v1.model.UserPermissionItem()
                        .functionGroup(
                            new com.backbase.accesscontrol.assignpermissions.api.integration.v1.model.FunctionGroupNameIdentifier()
                                .serviceAgreementExternalId(upi.getServiceAgreementExternalId())
                                .name(upi.getFunctionGroupName())
                        )
                        .dataGroups(upi.getDataGroups().stream()
                            .map(
                                udg -> new com.backbase.accesscontrol.assignpermissions.api.integration.v1.model.DataGroupNameIdentifier()
                                    .name(udg.getDataGroupName())
                                    .dataGroupType(udg.getDataGroupType())
                                    .serviceAgreementExternalId(udg.getServiceAgreementExternalId()))
                            .collect(Collectors.toList())
                        )).collect(Collectors.toList()))
        ).collect(Collectors.toList());
    }

    /**
     * Retrieves function groups by service agreement id, filter any non-system and convert resulting list into a set of
     * ids.
     */
    private Mono<Set<String>> getAssociatedSystemFunctionsIds(BatchProductGroupTask task) {
        return functionGroupServiceApi.getFunctionGroups(task.getData().getServiceAgreement().getInternalId())
            .onErrorResume(WebClientResponseException.class, e -> {
                task.error(ACCESS_GROUP, "assign-permissions", "failed",
                    task.getData().getServiceAgreement().getExternalId(),
                    task.getData().getServiceAgreement().getInternalId(), e, e.getResponseBodyAsString(),
                    "Failed to fetch function groups");
                return Mono.error(new StreamTaskException(task, e,
                    "Failed to fetch function groups: " + e.getResponseBodyAsString()));
            })
            .map(GetFunctionGroups::getFunctionGroups)
            .switchIfEmpty(Mono.just(Collections.emptyList()))
            .flatMapIterable(Function.identity())
            .filter(functionGroup -> FunctionGroupItem.TypeEnum.SYSTEM.equals(functionGroup.getType()))
            .map(FunctionGroupItem::getId)
            .collect(Collectors.toSet());
    }

    /**
     * Request each user permissions and add those to the request.
     *
     * @param task                   - Current task
     * @param request                - Input user permissions list
     * @param systemFunctionGroupIds - A set of system function group ids that belong to service agreement
     */
    private Mono<List<UserWithPermissions>> mergeUserPermissions(BatchProductGroupTask task,
        List<UserWithPermissions> request, Set<String> systemFunctionGroupIds) {

        return Flux.fromIterable(request)
            .flatMap(userPermissionItem -> assignPermissionsServiceApi.getUserPermissions(
                    userPermissionItem.getUser().getInternalId(),
                    task.getData().getServiceAgreement().getInternalId())
                .onErrorResume(NotFound.class, e -> Mono.empty())
                .map(UserPermissions::getPermissions)
                .map(items -> items.stream()
                    // System Function Group should not be part of PUT permissions request as it cannot be modified
                    .filter(
                        existingPermission -> !systemFunctionGroupIds.contains(existingPermission.getFunctionGroupId()))
                    .collect(Collectors.toList())
                )
                .map(existingUserPermissions -> {
                    log.info("Retrieved permissions for user with externalId {} : {}",
                        userPermissionItem.getUser().getExternalId(),
                        existingUserPermissions.stream()
                            .map(p -> p.getFunctionGroupId() + " : [" + p.getDataGroupIds() + "] ")
                            .collect(Collectors.toList()));

                    UserWithPermissions mergedUserPermissions = new UserWithPermissions(
                        userPermissionItem.getUser(), userPermissionItem.getServiceAgreement()
                    );

                    //Convert all persisted permissions, each one is a separate data group combination
                    List<UserAssignedFunctionGroup> permissionItems = new ArrayList<>();
                    existingUserPermissions.forEach(userPermission -> permissionItems.add(
                        new UserAssignedFunctionGroup()
                            .setFunctionGroupId(userPermission.getFunctionGroupId())
                            .setDataGroups(nullableCollectionToStream(userPermission.getDataGroupIds())
                                .map(dg -> new UserAssignedDataGroup()
                                    .setDataGroupId(dg)
                                    .setServiceAgreementExternalId(
                                        task.getData().getServiceAgreement().getExternalId()))
                                .toList())));

                    //Merge each requested function group into its first persisted combination, or add it.
                    //Skipped when a combination already holds all requested data groups: persisted
                    //combinations come back in no fixed order, so "first" differs between runs.
                    mergeByFunctionGroup(userPermissionItem.getPermissionItems()).forEach(requested -> {
                        List<UserAssignedFunctionGroup> combinations = permissionItems.stream()
                            .filter(item -> item.getFunctionGroupId().equals(requested.getFunctionGroupId()))
                            .toList();
                        if (combinations.isEmpty()) {
                            permissionItems.add(requested);
                        } else if (combinations.stream().noneMatch(item -> containsAllDataGroups(item, requested))) {
                            mergeInto(combinations.getFirst(), requested);
                        }
                    });

                    mergedUserPermissions.setPermissionItems(removeRejectedCombinations(permissionItems));
                    return mergedUserPermissions;
                })
            ).flatMap(userPermission -> enrichUserPermissions(task, userPermission))
            .collectList();
    }

    /**
     * Merges the requested permission items into one item per function group, keeping the first occurrence order.
     * Only for the request: persisted items of the same function group are separate data group combinations.
     */
    private static List<UserAssignedFunctionGroup> mergeByFunctionGroup(List<UserAssignedFunctionGroup> items) {
        Map<String, UserAssignedFunctionGroup> byFunctionGroup = new LinkedHashMap<>();
        for (UserAssignedFunctionGroup item : items) {
            UserAssignedFunctionGroup merged = byFunctionGroup.get(item.getFunctionGroupId());
            if (merged == null) {
                byFunctionGroup.put(item.getFunctionGroupId(), new UserAssignedFunctionGroup()
                    .setFunctionGroupId(item.getFunctionGroupId())
                    .setFunctionGroupName(item.getFunctionGroupName())
                    .setServiceAgreementId(item.getServiceAgreementId())
                    .setServiceAgreementExternalId(item.getServiceAgreementExternalId())
                    .setDataGroups(distinctDataGroups(nullableCollectionToStream(item.getDataGroups()))));
            } else {
                mergeInto(merged, item);
            }
        }
        return new ArrayList<>(byFunctionGroup.values());
    }

    private static void mergeInto(UserAssignedFunctionGroup target, UserAssignedFunctionGroup source) {
        if (target.getFunctionGroupName() == null) {
            target.setFunctionGroupName(source.getFunctionGroupName());
        }
        if (target.getServiceAgreementId() == null) {
            target.setServiceAgreementId(source.getServiceAgreementId());
        }
        if (target.getServiceAgreementExternalId() == null) {
            target.setServiceAgreementExternalId(source.getServiceAgreementExternalId());
        }
        target.setDataGroups(distinctDataGroups(Stream.concat(nullableCollectionToStream(target.getDataGroups()),
            nullableCollectionToStream(source.getDataGroups()))));
    }

    private static boolean containsAllDataGroups(UserAssignedFunctionGroup item, UserAssignedFunctionGroup requested) {
        Set<String> dataGroupIds = nullableCollectionToStream(item.getDataGroups())
            .map(UserAssignedDataGroup::getDataGroupId).collect(Collectors.toSet());
        return nullableCollectionToStream(requested.getDataGroups())
            .allMatch(dg -> dataGroupIds.contains(dg.getDataGroupId()));
    }

    /**
     * Removes the combinations access-control rejects: a data group repeated in one combination, a function group
     * with the same data groups twice, and a function group both with and without data groups.
     */
    private static List<UserAssignedFunctionGroup> removeRejectedCombinations(List<UserAssignedFunctionGroup> items) {
        Set<String> functionGroupsWithDataGroups = items.stream()
            .filter(item -> item.getDataGroups() != null && !item.getDataGroups().isEmpty())
            .map(UserAssignedFunctionGroup::getFunctionGroupId)
            .collect(Collectors.toSet());
        Map<String, Set<Set<String>>> combinationsByFunctionGroup = new HashMap<>();
        List<UserAssignedFunctionGroup> result = new ArrayList<>();
        for (UserAssignedFunctionGroup item : items) {
            List<UserAssignedDataGroup> dataGroups =
                distinctDataGroups(nullableCollectionToStream(item.getDataGroups()));
            if (dataGroups.isEmpty() && functionGroupsWithDataGroups.contains(item.getFunctionGroupId())) {
                continue;
            }
            Set<String> dataGroupIds = dataGroups.stream().map(UserAssignedDataGroup::getDataGroupId)
                .collect(Collectors.toSet());
            if (combinationsByFunctionGroup.computeIfAbsent(item.getFunctionGroupId(), id -> new HashSet<>())
                .add(dataGroupIds)) {
                result.add(item.setDataGroups(dataGroups));
            }
        }
        return result;
    }

    private static List<UserAssignedDataGroup> distinctDataGroups(Stream<UserAssignedDataGroup> dataGroups) {
        Set<String> seen = new HashSet<>();
        return dataGroups.filter(dg -> seen.add(dg.getDataGroupId())).collect(Collectors.toCollection(ArrayList::new));
    }

    private Mono<UserWithPermissions> enrichUserPermissions(BatchProductGroupTask task,
        UserWithPermissions userWithPermissionsMono) {
        return Mono.just(userWithPermissionsMono)
            // All the mappings below are just to fill missing names and external ids in order to be able to use
            // batch-update-permissions integration-api, because there is no batch-update-permissions service-api.
            // I will try to bring back the batch-update-permissions service-api in access-control!

            .flatMap(userWithPermissions -> {
                //fetch missing function group name and service agreement id
                Set<String> functionGroupIdsWithMissingName = userWithPermissions.getPermissionItems().stream()
                    .filter(item -> item.getFunctionGroupName() == null)
                    .map(UserAssignedFunctionGroup::getFunctionGroupId)
                    .collect(Collectors.toSet());

                if (!functionGroupIdsWithMissingName.isEmpty()) {
                    log.info("Fetching missing function group names for ids: {}",
                        String.join(",", functionGroupIdsWithMissingName));
                    return Mono.just(functionGroupIdsWithMissingName)
                        .flatMapMany(this::getAllFunctionGroups)
                        .onErrorResume(WebClientResponseException.class, throwable -> Mono.error(
                            new StreamTaskException(task, throwable,
                                "Failed to fetch Function Group Details for functionGroupIds: " + String.join(",",
                                    functionGroupIdsWithMissingName))))
                        .collectMap(FunctionGroupItem::getId, Function.identity())
                        .flatMap(functionGroupItemMap -> {
                            userWithPermissions.getPermissionItems().forEach(item -> {
                                if (item.getFunctionGroupName() == null) {
                                    FunctionGroupItem functionGroupItem = functionGroupItemMap.get(
                                        item.getFunctionGroupId());
                                    if (functionGroupItem != null) {
                                        item.setFunctionGroupName(functionGroupItem.getName());
                                        item.setServiceAgreementId(functionGroupItem.getServiceAgreementId());
                                    }
                                }
                            });
                            return Mono.just(userWithPermissions);
                        });
                }
                return Mono.just(userWithPermissions);
            })
            .flatMap(userWithPermissions -> {
                //fill missing service agreement external ids
                ServiceAgreement serviceAgreement = task.getData().getServiceAgreement();
                for (UserAssignedFunctionGroup permissionItem : userWithPermissions.getPermissionItems()) {
                    //this should cover most fo the cases
                    if (permissionItem.getServiceAgreementId().equals(serviceAgreement.getInternalId())) {
                        permissionItem.setServiceAgreementExternalId(serviceAgreement.getExternalId());
                    }
                }

                //fetch missing service agreement external ids
                Set<String> serviceAgreementIdsForMissingExternalIds = userWithPermissions.getPermissionItems()
                    .stream()
                    .filter(item -> item.getServiceAgreementExternalId() == null)
                    .map(UserAssignedFunctionGroup::getServiceAgreementId)
                    .collect(Collectors.toSet());

                if (!serviceAgreementIdsForMissingExternalIds.isEmpty()) {
                    log.info("Fetching missing service agreement external ids for ids: {}",
                        String.join(",", serviceAgreementIdsForMissingExternalIds));
                    return Flux.fromIterable(serviceAgreementIdsForMissingExternalIds)
                        //there is no batch api to fetch multiple service agreements by ids
                        //but this should be a small list anyway
                        .flatMap(serviceAgreementServiceApi::getServiceAgreementById)
                        .onErrorResume(WebClientResponseException.class, throwable -> Mono.error(
                            new StreamTaskException(task, throwable,
                                "Failed to fetch Service Agreement Details for serviceAgreementIds: " + String.join(",",
                                    serviceAgreementIdsForMissingExternalIds))))
                        .collectMap(
                            com.backbase.accesscontrol.serviceagreement.api.service.v1.model.ServiceAgreement::getId,
                            Function.identity())
                        .flatMap(functionGroupItemMap -> {
                            userWithPermissions.getPermissionItems().forEach(item -> {
                                if (item.getServiceAgreementExternalId() == null) {
                                    var sa = functionGroupItemMap.get(item.getServiceAgreementId());
                                    if (sa != null) {
                                        item.setServiceAgreementExternalId(sa.getExternalId());
                                    }
                                }
                            });
                            return Mono.just(userWithPermissions);
                        });
                }
                return Mono.just(userWithPermissions);
            })
            .flatMap(userWithPermissions -> {
                //fetch missing data group names and types
                Set<String> dataGroupsToFetchIds = userWithPermissions.getPermissionItems()
                    .stream()
                    .map(UserAssignedFunctionGroup::getDataGroups)
                    .flatMap(Collection::stream)
                    .filter(dg -> dg.getDataGroupName() == null || dg.getDataGroupType() == null)
                    .map(UserAssignedDataGroup::getDataGroupId)
                    .collect(Collectors.toSet());

                if (!dataGroupsToFetchIds.isEmpty()) {
                    log.info("Fetching missing data group names and types for ids: {}",
                        String.join(",", dataGroupsToFetchIds));
                    return Mono.just(dataGroupsToFetchIds)
                        .flatMapMany(this::getAllDataGroups)
                        .onErrorResume(WebClientResponseException.class, throwable -> Mono.error(
                            new StreamTaskException(task, throwable,
                                "Failed to fetch Data Group Details for dataGroupIds: " + String.join(",",
                                    dataGroupsToFetchIds))))
                        .collectMap(DataGroup::getId, Function.identity())
                        .flatMap(dataGroupMap -> {
                            for (UserAssignedFunctionGroup item : userWithPermissions.getPermissionItems()) {
                                for (UserAssignedDataGroup dataGroup : item.getDataGroups()) {
                                    DataGroup dg = dataGroupMap.get(dataGroup.getDataGroupId());
                                    if (dg != null) {
                                        if (dataGroup.getDataGroupName() == null) {
                                            dataGroup.setDataGroupName(dg.getName());
                                        }
                                        if (dataGroup.getDataGroupType() == null) {
                                            dataGroup.setDataGroupType(dg.getType());
                                        }
                                    }
                                }
                            }
                            return Mono.just(userWithPermissions);
                        });
                }
                return Mono.just(userWithPermissions);
            });
    }

    private String prettyPrint(UserAssignedFunctionGroup functionGroup) {
        return " functionGroup: " + functionGroup.getFunctionGroupId() +
            " dataGroupIds: " + prettyPrintPresentationDataGroups(functionGroup.getDataGroups());
    }

    private String prettyPrintUserAssignedPermissions(UserWithPermissions userPermissionItems) {
        return "User: " + userPermissionItems.getUser().getExternalId() +
            " Service Agreement: " + userPermissionItems.getServiceAgreement().getExternalId() +
            " Function & Data Groups: " + userPermissionItems.getPermissionItems().stream()
            .map(this::prettyPrint).collect(Collectors.joining(", "));

    }


    private String prettyPrintPresentationDataGroups(Collection<UserAssignedDataGroup> dataGroupIdentifiers) {
        if (CollectionUtils.isEmpty(dataGroupIdentifiers)) {
            return "NO DATA GROUP IDS!";
        }
        return String.join(",", dataGroupIdentifiers.stream().map(UserAssignedDataGroup::getDataGroupId).toList());
    }

    private String prettyPrintDataGroups(Collection<UserWithPermissions> userPermissionItems) {
        return userPermissionItems.stream().map(UserWithPermissions::getPermissionItems)
            .flatMap(Collection::stream)
            .map(item -> "functionGroupIdentifier: " + item.getFunctionGroupId()
                + " dataGroupItems: [" + String.join(",",
                item.getDataGroups().stream().map(UserAssignedDataGroup::getDataGroupId).collect(
                    Collectors.toSet())) + "]")
            .collect(Collectors.joining(", "));
    }

    private String prettyPrintExternalIds(Collection<UserWithPermissions> r) {
        return r.stream().map(UserWithPermissions::getUser).map(User::getExternalId).collect(Collectors.joining(", "));
    }

    private List<UserPermissionItem> functionGroupsWithDataGroup(JobProfileUser jobProfileUser,
        ProductGroup productGroup) {
        /// Must also include existing function groupss!!

        return jobProfileUser.getBusinessFunctionGroups().stream()
            .map(businessFunctionGroup -> new UserPermissionItem()
                .functionGroupId(businessFunctionGroup.getId())
                .dataGroupIds(Set.of(productGroup.getInternalId())))
            .collect(Collectors.toList());
    }

    /**
     * Link all products in Product Group with Service Agreement.
     *
     * @param streamTask Stream Task containing Product Group to link to Service Agreement
     * @return Product Group
     */
    public Mono<ProductGroupTask> setupProductGroups(ProductGroupTask streamTask) {
        streamTask.info(ACCESS_GROUP, "setup-product-group", "", streamTask.getProductGroup().getName(), null,
            "Setting up Data Group for: %s and Service Agreement: %s", streamTask.getData().getName(),
            streamTask.getData().getServiceAgreement().getExternalId());
        ProductGroup productGroup = streamTask.getData();
        ServiceAgreement serviceAgreement = productGroup.getServiceAgreement();

        return getExistingDataGroups(serviceAgreement.getInternalId(), productGroup.getProductGroupType().name())
            .doOnNext(dataGroupItem -> streamTask.info(ACCESS_GROUP, "setup-product-group", "exists",
                productGroup.getProductGroupType().name(), dataGroupItem.getId(), "Data Group already exists"))
            .onErrorResume(WebClientResponseException.BadRequest.class, e -> {
                streamTask.error(ACCESS_GROUP, "setup-product-group", "failed", serviceAgreement.getExternalId(),
                    serviceAgreement.getInternalId(),
                    "Failed to setup Access Group groups for Service Agreement: " + serviceAgreement.getInternalId());
                return Mono.error(new StreamTaskException(streamTask, e,
                    "Failed to setup Access Group for Service Agreement: " + serviceAgreement.getInternalId()));

            })
//            .filter(item -> isEquals(productGroup, item))
            .collectList()
            .doOnNext(dataGroupItem -> log.debug("Dataground found: {}", dataGroupItem))
            .flatMap(existingAccessGroups -> {
                Optional<DataGroup> first = existingAccessGroups.stream()
                    .filter(dataGroupItem -> dataGroupItem.getName().equals(productGroup.getName())).findFirst();
                return first.map(
                        dataGroupItem -> updateAccessGroupWithArrangementIds(dataGroupItem, productGroup, streamTask))
                    .orElseGet(() -> createArrangementDataAccessGroup(serviceAgreement, streamTask.getProductGroup(),
                        streamTask).cast(ProductGroup.class));
            }).map(streamTask::data);
    }

    public Mono<BatchProductGroupTask> updateExistingDataGroupsBatch(BatchProductGroupTask task,
        List<DataGroup> existingDataGroups, List<BaseProductGroup> productGroups) {
        List<DataItemBatchUpdate> batchUpdateRequest = new ArrayList<>();
        final Map<String, String> affectedArrangementsInternalToExternalIds = Stream.concat(
                productGroups.stream()
                    .flatMap(StreamUtils::getAllProducts)
                    .filter(Objects::nonNull)
                    .map(p -> new java.util.AbstractMap.SimpleEntry<>(p.getInternalId(), p.getExternalId())),
                productGroups.stream()
                    .map(BaseProductGroup::getCustomDataGroupItems)
                    .filter(Objects::nonNull)
                    .flatMap(List::stream)
                    .map(i -> new java.util.AbstractMap.SimpleEntry<>(i.getInternalId(), i.getExternalId())))
            .filter(e -> e.getKey() != null && e.getValue() != null)
            .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue, (a, b) -> a));

        Mono<Map<String, String>> affectedArrangementsMono =
            // if REPLACE mode, existing products (not sent in the request) also need to be added to the set of affected arrangements.
            task.getIngestionMode().isDataGroupsReplaceEnabled()
                ? Mono.defer(() -> {
                    Set<String> existingInternalIds = existingDataGroups.stream()
                        .map(DataGroup::getItems)
                        .filter(Objects::nonNull)
                        .flatMap(Set::stream)
                        .collect(Collectors.toSet());
                    if (existingInternalIds.isEmpty()) {
                        return Mono.just(affectedArrangementsInternalToExternalIds);
                    }
                    // Fetch external ids for existing arrangements (used to call access-control api to add/remove data group items).
                    return arrangementsApiService.postSearchArrangements(
                            new ArrangementsSearchesPostRequest()
                                .arrangementIds(existingInternalIds)
                                .size(existingInternalIds.size()))
                        .map(ArrangementSearchesListResponse::getArrangementElements)
                        .defaultIfEmpty(Collections.emptyList())
                        .map(items -> {
                            Map<String, String> merged = new HashMap<>(affectedArrangementsInternalToExternalIds);
                            items.forEach(item -> {
                                if (existingInternalIds.contains(item.getId())) {
                                    merged.putIfAbsent(item.getId(), item.getExternalArrangementId());
                                }
                            });
                            return merged;
                        });
            }
            ) : Mono.just(affectedArrangementsInternalToExternalIds);

        return affectedArrangementsMono.flatMap(affectedArrangements -> {
            existingDataGroups.forEach(dbsDataGroup -> {
                // get group matching  DBS one.
                Optional<BaseProductGroup> pg = productGroups.stream()
                    .filter(it -> isEquals(it, dbsDataGroup))
                    .findFirst();
                // it should be external data item ids (both add and remove)
                Set<String> arrangementsToAdd = new HashSet<>();
                Set<String> arrangementsToRemove = new HashSet<>();
                affectedArrangements.forEach((internalId, externalId) -> pg.ifPresent(p -> {
                    boolean shouldBeInGroup =
                        StreamUtils.getInternalProductIds(pg.get()).contains(internalId) ||
                            pg.get().getCustomDataGroupItems().stream()
                                .map(CustomDataGroupItem::getInternalId)
                                .anyMatch(internalId::equals);
                    if (dbsDataGroup.getItems() != null && !dbsDataGroup.getItems().contains(internalId) && shouldBeInGroup) {
                        // ADD.
                        log.debug("Arrangement item {} with External Id {} to be added to Data Group {}",
                            internalId, externalId, dbsDataGroup.getName());
                        arrangementsToAdd.add(externalId);
                    }
                    if (dbsDataGroup.getItems().contains(internalId) && !shouldBeInGroup) {
                        // REMOVE.
                        log.debug("Arrangement item {} with External Id {} to be removed from Data Group {}",
                            internalId, externalId, dbsDataGroup.getName());
                        arrangementsToRemove.add(externalId);
                    }
                }));
                if (!CollectionUtils.isEmpty(arrangementsToAdd)) {
                    batchUpdateRequest.add(new DataItemBatchUpdate()
                        .dataGroupIdentifier(new DataGroupNameIdentifier()
                            .name(dbsDataGroup.getName())
                            .dataGroupType(dbsDataGroup.getType())
                            .externalServiceAgreementId(task.getData().getServiceAgreement().getExternalId()))
                        .action(Action.ADD)
                        .dataItems(arrangementsToAdd)
                    );
                }
                if (!CollectionUtils.isEmpty(arrangementsToRemove)) {
                    batchUpdateRequest.add(new DataItemBatchUpdate()
                        .dataGroupIdentifier(new DataGroupNameIdentifier()
                            .name(dbsDataGroup.getName())
                            .dataGroupType(dbsDataGroup.getType())
                            .externalServiceAgreementId(task.getData().getServiceAgreement().getExternalId()))
                        .action(Action.REMOVE)
                        .dataItems(arrangementsToRemove)
                    );
                }
            });
            if (CollectionUtils.isEmpty(batchUpdateRequest)) {
                log.debug("All Product Groups are up to date.");
                task.info(ACCESS_GROUP, "update", "SUCCESS", prettyPrintProductGroupNames(task), null,
                    "All Product Groups are up to date.");
                return Mono.just(task);
            }
            return updateDataGroupItems(batchUpdateRequest)
                .doOnNext(response ->
                    task.info(ACCESS_GROUP, "update", response.getStatus().toString(), response.getResourceId(), null,
                        "Product group updated.")
                )
                .onErrorResume(WebClientResponseException.class, e -> {
                    task.error(ACCESS_GROUP, "product-group", "failed",
                        task.getData().getServiceAgreement().getExternalId(),
                        task.getData().getServiceAgreement().getInternalId(), e, e.getResponseBodyAsString(),
                        "Failed to update product groups");
                    return Mono.error(new StreamTaskException(task, e,
                        "Failed Update Product groups: " + e.getResponseBodyAsString()));
                })
                .collectList()
                .thenReturn(task);
        });
    }

    @NotNull
    private String prettyPrintProductGroupNames(BatchProductGroupTask task) {
        return task.getBatchProductGroup().getProductGroups().stream().map(BaseProductGroup::getName)
            .collect(Collectors.joining(","));
    }

    public Flux<com.backbase.accesscontrol.datagroup.api.integration.v1.model.BatchResponseItemExtended> updateDataGroupItems(
        List<DataItemBatchUpdate> request) {
        return dataGroupIntegrationApi.batchUpdateDataItems(request)
            .map(r -> batchResponseUtils.checkBatchResponseItem(r, "Product Groups Update", r.getStatus().toString(),
                r.getResourceId(), r.getErrors()));
    }

    public Flux<DataGroup> getExistingDataGroups(String serviceAgreementInternalId, String type) {
        return fetchAllDataGroupPages(serviceAgreementInternalId, type, null, 1000);
    }

    public Flux<DataGroup> fetchAllDataGroupPages(String serviceAgreementInternalId, String type, String cursor,
        int size) {
        return dataGroupServiceApi.getDataGroups(serviceAgreementInternalId, type, true, cursor, size)
            .expand(response -> {
                if (response.getDataGroups().isEmpty() || response.getDataGroups().size() < size) {
                    return Mono.empty();
                } else {
                    return dataGroupServiceApi.getDataGroups(serviceAgreementInternalId, type, true,
                        response.getNextPage(), size);
                }
            })
            .flatMap(response -> Flux.fromIterable(response.getDataGroups()));
    }

    /**
     * Return Data Group Items linked to a Service Agreement.
     *
     * @param serviceAgreementId Service Agreement Internal ID
     * @return List of IDs
     */
    @SuppressWarnings("WeakerAccess")
    public Flux<String> getDataGroupItemIdsByServiceAgreementId(String serviceAgreementId) {
        return getArrangementInternalIdsForServiceAgreement(serviceAgreementId);
    }

    /**
     * Setup Business Function Groups and link them to the Service Agreement.
     *
     * @param streamTask
     * @param serviceAgreement       Service Agreement
     * @param businessFunctionGroups Business function groups to connect to service agreement.
     * @return Job Profile User with updated Function Groups
     */
    public Mono<List<BusinessFunctionGroup>> setupFunctionGroups(StreamTask streamTask,
        ServiceAgreement serviceAgreement, List<BusinessFunctionGroup> businessFunctionGroups) {

        streamTask.info(FUNCTION_GROUP, SETUP_FUNCTION_GROUP, "", serviceAgreement.getExternalId(),
            serviceAgreement.getInternalId(), "Setting up %s Business Functions for Service Agreement: %s",
            businessFunctionGroups.size(), serviceAgreement.getName());
        log.info("Setup {} Business Function for Service Agreement: {}", businessFunctionGroups.size(),
            serviceAgreement.getExternalId());
        return getFunctionGroups(streamTask, serviceAgreement)
            .collectList()
            .flatMap(functionGroups -> {
                    log.debug("functionGroups: {}", functionGroups);
                    List<BusinessFunctionGroup> newBusinessGroups =
                        getNewBusinessGroups(businessFunctionGroups, functionGroups);
                    return Flux.fromIterable(newBusinessGroups)
                        .flatMap(bfg -> createBusinessFunctionGroup(streamTask, serviceAgreement, bfg))
                        .collectList()
                        .flatMap(bfg -> {
                            List<BusinessFunctionGroup> existingBusinessGroups =
                                getExistingBusinessGroups(businessFunctionGroups, functionGroups,
                                    serviceAgreement.getInternalId());
                            log.debug("existingBusinessGroups: {}", existingBusinessGroups);
                            return updateBatchBusinessFunctionGroup(streamTask, serviceAgreement, existingBusinessGroups)
                                .flatMap(updated -> {
                                    bfg.addAll(existingBusinessGroups);
                                    return Mono.just(bfg);
                                });
                        });
                }
            );
    }

    /**
     * Retrieve list of IDs from external Service Agreement ID.
     *
     * @param externalServiceAgreementId External Service Agreement ID
     * @param type                       Type of objects to retrieve
     * @return list of ids
     */
    public Flux<String> getDataGroupItemIdsByExternalServiceAgreementId(String externalServiceAgreementId,
        String type) {
        return getServiceAgreementByExternalId(externalServiceAgreementId)
            .flatMapMany(serviceAgreement -> getExistingDataGroups(serviceAgreement.getInternalId(), type))
            .mapNotNull(DataGroup::getItems)
            .flatMapIterable(Function.identity());
    }

    public boolean isEquals(BaseProductGroup productGroup, DataGroup item) {
        return item.getName().equals(productGroup.getName());
    }

    private boolean productGroupAndDataGrouItemEquals(BusinessFunctionGroup businessFunctionGroup,
        FunctionGroupItem getFunctionGroupsFunctionGroupItem) {
        return getFunctionGroupsFunctionGroupItem.getName().equals(businessFunctionGroup.getName());
    }


    private Mono<ProductGroup> updateAccessGroupWithArrangementIds(DataGroup dataGroup,
        ProductGroup productGroup, StreamTask streamTask) {

        streamTask.info(ACCESS_GROUP, "update-access-group", "", dataGroup.getName(),
            dataGroup.getId(), "Updating Data Group");

        log.info("Updating Data Access Group: {}", dataGroup.getId());

        Set<String> dataItems = Stream.concat(
                StreamUtils.getInternalProductIds(productGroup).stream(),
                StreamUtils.getCustomDataGroupItems(productGroup).stream())
            .collect(Collectors.toSet());

        DataGroupUpdateRequest dataGroupUpdateRequest = new DataGroupUpdateRequest();
        dataGroupUpdateRequest.setDescription(dataGroup.getDescription());
        dataGroupUpdateRequest.setName(dataGroup.getName());
        dataGroupUpdateRequest.setType(dataGroup.getType());
        dataGroupUpdateRequest.setDataItems(dataItems);
        dataGroupUpdateRequest.setAdditions(dataGroup.getAdditions());
        dataGroupUpdateRequest.setMetadata(dataGroup.getMetadata());

        return dataGroupServiceApi.updateDataGroup(dataGroup.getId(), dataGroupUpdateRequest)
            .onErrorResume(WebClientResponseException.class, badRequest -> {
                streamTask.error(ACCESS_GROUP, "update-access-group", "failed", productGroup.getName(),
                    dataGroup.getId(), badRequest, badRequest.getResponseBodyAsString(),
                    "Failed to update access group");
                log.error("Error Updating data access group: {}", badRequest.getResponseBodyAsString());
                return Mono.error(
                    new StreamTaskException(streamTask, badRequest, "Failed to update Data Access Group"));
            })
            .thenReturn(productGroup)
            .map(pg -> {
                streamTask.info(ACCESS_GROUP, "update-access-group", "updated", pg.getName(),
                    dataGroup.getId(),
                    "Updated Data Access Group: %s", pg.getName());
                log.info("Updated Data Access Group: {}", pg.getName());
                pg.setInternalId(dataGroup.getId());
                return pg;
            });
    }


    public Mono<BaseProductGroup> createArrangementDataAccessGroup(ServiceAgreement serviceAgreement,
        BaseProductGroup productGroup, StreamTask streamTask) {
        streamTask.info(ACCESS_GROUP, CREATE_ACCESS_GROUP, "", productGroup.getName(), null, "Create new Data Group");

        log.info("Creating Data Access Group: {}", productGroup.getName());

        Set<String> dataItems = Stream.concat(StreamUtils.getInternalProductIds(productGroup).stream(),
                StreamUtils.getCustomDataGroupItems(productGroup).stream())
            .collect(Collectors.toSet());
        log.info("Data Access Group data items: {}", dataItems);
        DataGroupCreateRequest dataGroupCreateRequest = new DataGroupCreateRequest();
        dataGroupCreateRequest.setName(productGroup.getName());
        dataGroupCreateRequest.setDescription(productGroup.getDescription());
        dataGroupCreateRequest.setServiceAgreementId(serviceAgreement.getInternalId());
        dataGroupCreateRequest.setItems(dataItems);
        dataGroupCreateRequest.setType(productGroup.getProductGroupType().name());
        if (dataGroupCreateRequest.getItems().stream().anyMatch(Objects::isNull)) {
            streamTask.error(ACCESS_GROUP, CREATE_ACCESS_GROUP, REJECTED, productGroup.getName(), null,
                "Data group items cannot have null items");
            throw new StreamTaskException(streamTask, "Data Group Items cannot have null items");
        }

        return dataGroupServiceApi.createDataGroup(dataGroupCreateRequest)
            .onErrorResume(WebClientResponseException.class, webClientResponseEx -> {
                String message = webClientResponseEx.getResponseBodyAsString();
                streamTask.error(ACCESS_GROUP, CREATE_ACCESS_GROUP, REJECTED, productGroup.getName(), null,
                    webClientResponseEx, message, "Unable to add data access group items");
                return Mono.error(new StreamTaskException(streamTask, webClientResponseEx, message));
            })
            .map(idItem -> {
                    streamTask.info(ACCESS_GROUP, CREATE_ACCESS_GROUP, CREATED, productGroup.getName(), idItem.getId(),
                        "Create new Data Group");
                    productGroup.setInternalId(idItem.getId());
                    return productGroup;
                }
            );

    }

    /**
     * Remove all permissions in service agreement  for specified user.
     *
     * @param serviceAgreementInternalId internal id of Service Agreement.
     * @param userInternalId             internal id of user.
     * @return Mono<Void>
     */
    public Mono<Void> removePermissionsForUser(String serviceAgreementInternalId, String userInternalId) {
        log.debug("Removing permissions from all Data Groups for user: {} in service agreement {}", userInternalId,
            serviceAgreementInternalId);
        return assignPermissionsServiceApi.putUserPermissions(
                userInternalId,
                serviceAgreementInternalId,
                List.of());
    }

    /**
     * Delete all Function Groups  defined in  service agreement.
     *
     * @param serviceAgreementInternalId Sevice Agreement internal idenetifier.
     * @param serviceAgreementExternalId
     * @return Mono<Void>
     */
    public Mono<Void> deleteFunctionGroupsForServiceAgreement(String serviceAgreementInternalId,
        String serviceAgreementExternalId) {
        log.debug("Retrieving Function Groups for Service Agreement {}", serviceAgreementInternalId);
        if (deletionProperties.getFunctionGroupItemType().equals(FunctionGroupItemType.NONE)) {
            log.info("Skipped deleting Function Groups due to deletion configuration set to NONE");
            return Mono.empty();
        }

        return functionGroupServiceApi.getFunctionGroups(serviceAgreementInternalId)
            .map(GetFunctionGroups::getFunctionGroups)
            .switchIfEmpty(Mono.just(Collections.emptyList()))
            .flatMapIterable(Function.identity())
            .filter(functionGroup -> FunctionGroupItem.TypeEnum.REFERENCE.equals(functionGroup.getType()))
            .filter(functionGroup -> functionGroup.getServiceAgreementId().equals(serviceAgreementInternalId))
            .map(FunctionGroupItem::getName)
            .map(name -> new FunctionGroupNameIdentifier().name(name)
                .serviceAgreementExternalId(serviceAgreementExternalId))
            .collectList()
            .map(functionGroupIntegrationApi::batchDeleteFunctionGroups)
            .flatMapMany(f -> f.map(r -> batchResponseUtils.checkBatchResponseItem(r, "Function  Group Removal",
                    r.getStatus().getValue(), r.getResourceId(), r.getErrors()))
                .collectList())
            .then();
    }

    /**
     * Retrieve all Reference Job Roles defined in  service agreement.
     *
     * @param serviceAgreementInternalId Sevice Agreement internal idenetifier.
     * @return Mono<List < GetFunctionGroupsFunctionGroupItem>>
     */
    public Mono<List<FunctionGroupItem>> getFunctionGroupsForServiceAgreement(String serviceAgreementInternalId) {
        log.debug("Retrieving Function Groups for Service Agreement {}", serviceAgreementInternalId);
        return functionGroupServiceApi.getFunctionGroups(serviceAgreementInternalId)
            .map(GetFunctionGroups::getFunctionGroups);
    }


    /**
     * Delete all administrators for specified Service Agreement.
     *
     * @param serviceAgreement Service Agreement object with internal and external Ids specified.
     * @return Mono<Void>
     */
    public Mono<Void> deleteAdmins(ServiceAgreement serviceAgreement) {
        log.debug("Removing admins for Service Agreement {}", serviceAgreement.getName());
        return serviceAgreementServiceApi.getServiceAgreementAdmins(serviceAgreement.getInternalId())
            .flatMapMany(admins -> Flux.fromIterable(admins.getAdmins().stream().map(Admin::getUserId).toList()))
            // get External  ID for each admin.
            // We need to  get the user by using the internal id to facilitate the delete for issue #46
            .flatMap(userId -> usersApi.getUserById(userId, true)).map(GetUser::getExternalId)
            .collectList()
            .doOnNext(adminIds -> log.debug("Found  admins: {}", adminIds))
            .map(adminsExternalIds -> adminsExternalIds.stream()
                .map(adminId -> new ServiceAgreementAdmin()
                    .externalServiceAgreementId(serviceAgreement.getExternalId())
                    .externalUserId(adminId))
                .collect(Collectors.toList()))
            .flatMap(admins -> {
                if (CollectionUtils.isEmpty(admins)) {
                    return Mono.empty();
                } else {
                    return serviceAgreementIntegrationApi.batchUpdateServiceAgreementAdmins(
                            new ServiceAgreementAdminsBatchUpdateRequest()
                                .action(com.backbase.accesscontrol.serviceagreement.api.integration.v1.model.Action.REMOVE)
                                .users(admins))
                        .map(r -> batchResponseUtils.checkBatchResponseItem(r, "Delete Admin", r.getStatus().getValue(),
                            r.getResourceId(), r.getErrors()))
                        .collectList()
                        .onErrorResume(WebClientResponseException.class, e -> {
                            log.error("Failed to delete admin: {}", e.getResponseBodyAsString(), e);
                            return Mono.error(e);
                        }).then();
                }
            });
    }

    public Mono<Void> deleteAdmins(ServiceAgreementV2 serviceAgreement) {
        log.debug("Removing admins for Service Agreement {}", serviceAgreement.getName());
        return serviceAgreementServiceApi.getServiceAgreementAdmins(serviceAgreement.getInternalId())
            .flatMapMany(admins -> Flux.fromIterable(admins.getAdmins().stream().map(Admin::getUserId).toList()))
            // get External  ID for each admin.
            // We need to  get the user by using the internal id to facilitate the delete for issue #46
            .flatMap(userId -> usersApi.getUserById(userId, true)).map(GetUser::getExternalId)
            .collectList()
            .doOnNext(adminIds -> log.debug("Found  admins: {}", adminIds))
            .map(adminsExternalIds -> adminsExternalIds.stream()
                .map(adminId -> new ServiceAgreementAdmin()
                    .externalServiceAgreementId(serviceAgreement.getExternalId())
                    .externalUserId(adminId))
                .collect(Collectors.toList()))
            .flatMap(admins -> {
                if (CollectionUtils.isEmpty(admins)) {
                    return Mono.empty();
                } else {
                    return serviceAgreementIntegrationApi.batchUpdateServiceAgreementAdmins(
                            new ServiceAgreementAdminsBatchUpdateRequest()
                                .action(com.backbase.accesscontrol.serviceagreement.api.integration.v1.model.Action.REMOVE)
                                .users(admins))
                        .map(r -> batchResponseUtils.checkBatchResponseItem(r, "Delete Admin", r.getStatus().getValue(),
                            r.getResourceId(), r.getErrors()))
                        .collectList()
                        .onErrorResume(WebClientResponseException.class, e -> {
                            log.error("Failed to delete admin: {}", e.getResponseBodyAsString(), e);
                            return Mono.error(e);
                        }).then();
                }
            });
    }

    /**
     * Get internal identifiers of all arrangements mentioned in all Data Groups for specified Service Agreement.
     *
     * @param serviceAgreementInternalId internal identifier of Service Agreement.
     * @return flux of arrangements internal ids.
     */
    public Flux<String> getArrangementInternalIdsForServiceAgreement(String serviceAgreementInternalId) {
        return getExistingDataGroups(serviceAgreementInternalId, "ARRANGEMENTS")
            .mapNotNull(DataGroup::getItems)
            .flatMapIterable(Function.identity());
    }

    private List<BusinessFunctionGroup> getExistingBusinessGroups(
        List<BusinessFunctionGroup> businessFunctionGroups,
        List<FunctionGroupItem> functionGroups,
        String serviceAgreementInternalId) {

        // resolved once, so a name clash is logged once per call and not once per business function group
        Map<String, FunctionGroupItem> preferredByName =
            FunctionGroupUtils.functionGroupsByName(functionGroups, serviceAgreementInternalId);

        return businessFunctionGroups.stream()
            .filter(businessFunctionGroup -> filter(functionGroups, businessFunctionGroup))
            .map(businessFunctionGroup -> {
                enrich(functionGroups, preferredByName, serviceAgreementInternalId, businessFunctionGroup);
                return businessFunctionGroup;
            })
            .collect(Collectors.toList());
    }

    /**
     * Resolve the function group a business function group refers to and set its id and service agreement id together.
     *
     * <p>An id that already points at a visible function group with the same name is authoritative. Otherwise, when several visible
     * function groups share the name: a local (DEFAULT) job role resolves to the one owned by the current service
     * agreement, anything else resolves to the REFERENCE one.
     */
    private void enrich(List<FunctionGroupItem> functionGroups, Map<String, FunctionGroupItem> preferredByName,
        String serviceAgreementInternalId, BusinessFunctionGroup businessFunctionGroup) {

        Optional<FunctionGroupItem> resolved = Optional.empty();
        if (businessFunctionGroup.getId() != null) {
            resolved = functionGroups.stream()
                .filter(item -> businessFunctionGroup.getId().equals(item.getId()))
                .filter(item -> productGroupAndDataGrouItemEquals(businessFunctionGroup, item))
                .findFirst();
        }
        if (resolved.isEmpty() && BusinessFunctionGroup.TypeEnum.DEFAULT.equals(businessFunctionGroup.getType())) {
            resolved = functionGroups.stream()
                .filter(item -> productGroupAndDataGrouItemEquals(businessFunctionGroup, item))
                .filter(item -> Objects.equals(serviceAgreementInternalId, item.getServiceAgreementId()))
                .findFirst();
        }
        if (resolved.isEmpty()) {
            resolved = Optional.ofNullable(preferredByName.get(businessFunctionGroup.getName()));
        }
        resolved.ifPresent(item -> {
            businessFunctionGroup.setId(item.getId());
            businessFunctionGroup.setServiceAgreementId(item.getServiceAgreementId());
        });
    }

    private boolean filter(List<FunctionGroupItem> functionGroups, BusinessFunctionGroup businessFunctionGroup) {
        return functionGroups.stream()
            .anyMatch(item -> productGroupAndDataGrouItemEquals(businessFunctionGroup, item));
    }

    private List<BusinessFunctionGroup> getNewBusinessGroups(List<BusinessFunctionGroup> businessFunctionGroups,
        List<FunctionGroupItem> functionGroups) {
        return businessFunctionGroups.stream()
            .filter(businessFunctionGroup -> isNewBusinessFunctionGroup(functionGroups, businessFunctionGroup))
            .collect(Collectors.toList());
    }

    private boolean isNewBusinessFunctionGroup(List<FunctionGroupItem> functionGroups,
        BusinessFunctionGroup businessFunctionGroup) {
        return functionGroups.stream()
            .noneMatch(item -> productGroupAndDataGrouItemEquals(businessFunctionGroup, item));
    }

    private Mono<BusinessFunctionGroup> createBusinessFunctionGroup(StreamTask streamTask,
        ServiceAgreement serviceAgreement, BusinessFunctionGroup businessFunctionGroup) {

        streamTask.info(FUNCTION_GROUP, SETUP_FUNCTION_GROUP, "create", serviceAgreement.getExternalId(), null,
            "Create new business function group: %s for service agreement: %s", businessFunctionGroup.getName(),
            serviceAgreement.getName());

        if (businessFunctionGroup.getDescription() == null) {
            businessFunctionGroup.setDescription(businessFunctionGroup.getName());
        }

        FunctionGroupCreateRequest functionGroupCreateRequest = new FunctionGroupCreateRequest();
        functionGroupCreateRequest.serviceAgreementId(serviceAgreement.getInternalId());
        functionGroupCreateRequest.setDescription(businessFunctionGroup.getDescription());
        functionGroupCreateRequest.setName(businessFunctionGroup.getName());
        functionGroupCreateRequest.setPermissions(getPermissions(businessFunctionGroup));
        functionGroupCreateRequest.setType(FunctionGroupCreateRequest.TypeEnum.CUSTOM);

        return functionGroupServiceApi.createFunctionGroup(functionGroupCreateRequest)
            .doOnError(WebClientResponseException.BadRequest.class, badRequest ->
                handleError(businessFunctionGroup, badRequest))
            .onErrorResume(WebClientResponseException.class, badRequest -> {
                streamTask.error(FUNCTION_GROUP, "ingest-function-groups", FAILED, streamTask.getName(), null,
                    badRequest, badRequest.getResponseBodyAsString(),
                    "Failed to setup Business Function Group: " + businessFunctionGroup.getName());
                return Mono.error(new StreamTaskException(streamTask, badRequest,
                    "Failed to setup Business Function Group: " + businessFunctionGroup.getName()
                        + " " + badRequest.getResponseBodyAsString()));
            })
            .doOnNext(idItem -> log.info("Created Business Function Group: {} with id: {}",
                businessFunctionGroup.getName(), idItem.getId()))
            .map(idItem -> {
                businessFunctionGroup.setId(idItem.getId());
                businessFunctionGroup.setServiceAgreementId(serviceAgreement.getInternalId());
                return businessFunctionGroup;
            });

    }

    private Mono<JobRole> createJobRole(StreamTask streamTask, ServiceAgreement serviceAgreement, JobRole jobRole) {

        streamTask.info(JOB_ROLE, SETUP_JOB_ROLE, "create", serviceAgreement.getExternalId(), null,
            "Create new job role: %s for service agreement: %s", jobRole.getName(), serviceAgreement.getName());

        if (jobRole.getDescription() == null) {
            jobRole.setDescription(jobRole.getName());
        }

        FunctionGroupIngest presentationIngestFunctionGroup = accessGroupMapper.toPresentation(jobRole);
        presentationIngestFunctionGroup.setPermissions(accessGroupMapper.toPresentation(jobRole.getFunctionGroups()));
        presentationIngestFunctionGroup.setExternalServiceAgreementId(serviceAgreement.getExternalId());
        presentationIngestFunctionGroup.setMetadata(jobRole.getMetadata());

        //Logic to map the job roles types
        if (CollectionUtils.isEmpty(jobRole.getFunctionGroups())) {
            throw new IllegalArgumentException(
                String.format("Unexpected no function groups for job role: %s", jobRole.getName()));
        }
        final var jobRoleType = jobRole.getFunctionGroups().getFirst().getType();
        if (!ObjectUtils.isEmpty(jobRoleType)) {
            switch (jobRoleType) {
                case TEMPLATE:
                    presentationIngestFunctionGroup.setType(FunctionGroupIngest.TypeEnum.REFERENCE);
                    break;
                case DEFAULT:
                    presentationIngestFunctionGroup.setType(FunctionGroupIngest.TypeEnum.CUSTOM);
                    break;
                default:
                    throw new IllegalArgumentException(
                        String.format("Unexpected enum constant: %s for job role: %s", jobRoleType, jobRole.getName()));
            }
        } else {
            log.debug("No function group job role type is provided, creating a Local Job Role");
            presentationIngestFunctionGroup.setType(FunctionGroupIngest.TypeEnum.CUSTOM);
        }

        return functionGroupIntegrationApi.ingestFunctionGroup(presentationIngestFunctionGroup)
            .doOnError(WebClientResponseException.BadRequest.class, badRequest ->
                handleError(jobRole, badRequest))
            .onErrorResume(WebClientResponseException.class, badRequest -> {
                streamTask.error(JOB_ROLE, "ingest-reference-job-role", FAILED, streamTask.getName(), null, badRequest,
                    badRequest.getResponseBodyAsString(),
                    "Failed to setup Job Role" + jobRole.getName());
                return Mono.error(new StreamTaskException(streamTask, badRequest,
                    "Failed to setup Job Role: " + jobRole.getName()
                        + " Response: " + badRequest.getResponseBodyAsString()));
            })
            .doOnNext(idItem -> log.info("Created Business Function Group: {} with id: {}",
                jobRole.getName(), idItem.getId()))
            .map(idItem -> {
                jobRole.setId(idItem.getId());
                return jobRole;
            });
    }

    private List<Permission> getPermissions(BusinessFunctionGroup businessFunctionGroup) {
        List<BusinessFunction> functions =
            Objects.requireNonNullElse(businessFunctionGroup.getFunctions(), Collections.emptyList());
        return functions.stream()
            .map(this::mapPresentationBusinessFunction)
            .collect(Collectors.toList());

    }

    private Permission mapPresentationBusinessFunction(BusinessFunction businessFunction) {
        Set<String> privileges = businessFunction.getPrivileges().stream()
            .map(Privilege::getPrivilege)
            .collect(Collectors.toSet());

        return new Permission().businessFunctionName(businessFunction.getName())
            .resourceName(businessFunction.getResourceName())
            .privileges(privileges);
    }

    public Flux<AssignedPermission> getAssignedPermissions(ServiceAgreement serviceAgreement, User user, String
        resourceName, String functionName, String privilege) {
        return permissionCheckServiceApi.getDataItemPermissions(user.getInternalId(), serviceAgreement.getInternalId(),
                functionName, resourceName, privilege, null, null)
            .doOnError(WebClientResponseException.InternalServerError.class, this::handleError)
            .flatMapIterable(UserDataItemPermissionsList::getDataItems)
            .map(permissionsList -> mapAssignedPermission(resourceName, functionName, privilege,
                permissionsList.getDataItem().getId())
            );
    }

    private AssignedPermission mapAssignedPermission(String resourceName, String functionName, String privilege,
        String dataItemId) {
        AssignedPermission assignedPermission = new AssignedPermission();
        assignedPermission.setPermittedObjectInternalIds(List.of(dataItemId));
        assignedPermission.setFunctionName(functionName);
        assignedPermission.setResourceName(resourceName);
        assignedPermission.setPrivileges(new com.backbase.stream.legalentity.model.Privilege().privilege(privilege));
        return assignedPermission;
    }

    public Mono<List<JobRole>> setupJobRoleForSa(StreamTask streamTask, ServiceAgreement serviceAgreement,
        Stream<JobRole> jobRoleStream) {

        Mono<Map<String, FunctionGroupItem>> functionGroupsFromDb = getFunctionGroupsForServiceAgreement(
            serviceAgreement.getInternalId())
            .map(list -> FunctionGroupUtils.functionGroupsByName(list, serviceAgreement.getInternalId()));

        var concurrency = accessControlProperties.getConcurrency();

        return functionGroupsFromDb.flatMap(functionGroupsMap ->
            Flux.fromStream(jobRoleStream)
                .flatMap(jobRole -> {
                    FunctionGroupItem matchingGroup = functionGroupsMap.get(jobRole.getName());
                    if (matchingGroup == null) {
                        log.debug("Creating new Job Role: {}", jobRole.getName());
                        return createJobRole(streamTask, serviceAgreement, jobRole);
                    } else {
                        log.debug("Updating existing Job Role: {}", jobRole.getName());
                        return updateJobRole(streamTask, serviceAgreement, jobRole, matchingGroup);
                    }
                }, concurrency)
                .collectList()
        );
    }

    public Mono<JobRole> setupJobRole(StreamTask streamTask, ServiceAgreement masterServiceAgreement, JobRole jobRole) {
        streamTask.info(JOB_ROLE, SETUP_JOB_ROLE, "", masterServiceAgreement.getExternalId(),
            masterServiceAgreement.getInternalId(), "Setting up %s Job Role for Service Agreement: %s",
            jobRole.getName(), masterServiceAgreement.getName());
        log.info("Setup {} job role for Service Agreement: {}", jobRole.getName(),
            masterServiceAgreement.getExternalId());

        return getFunctionGroups(streamTask, masterServiceAgreement)
            .collectList()
            .flatMap(functionGroups -> {
                if (functionGroups.stream().noneMatch(fg -> fg.getName().equals(jobRole.getName()))) {
                    log.debug("New Job Role to create: {}", jobRole.getName());
                    return createJobRole(streamTask, masterServiceAgreement, jobRole);
                } else {
                    log.debug("Job Role Already exists: {}; Should be updated", jobRole.getName());
                    List<FunctionGroupItem> collect =
                        functionGroups.stream().filter(fg -> fg.getName().equals(jobRole.getName()))
                            .collect(Collectors.toList());
                    if (collect.isEmpty()) {
                        return Mono.just(jobRole);
                    }
                    if (collect.size() > 1) {
                        return Mono.error(new RuntimeException("More than one same job role"));
                    }
                    return updateJobRole(streamTask, masterServiceAgreement, jobRole, collect.get(0));
                }
            });
    }

    private Mono<? extends JobRole> updateJobRole(StreamTask streamTask, ServiceAgreement serviceAgreement,
        JobRole jobRole, FunctionGroupItem functionGroupItem) {

        log.info("Start Job Role updating: {}", functionGroupItem.getName());
        streamTask.info(JOB_ROLE, SETUP_JOB_ROLE, "update", serviceAgreement.getExternalId(), null,
            "Update job role: %s for service agreement: %s", jobRole.getName(), serviceAgreement.getName());

        if (jobRole.getDescription() == null) {
            jobRole.setDescription(jobRole.getName());
        }

        FunctionGroupBatchPutItem putRequestBody = new FunctionGroupBatchPutItem()
            .identifier(new FunctionGroupNameIdentifier().name(jobRole.getName())
                .serviceAgreementExternalId(serviceAgreement.getExternalId()))
            .newValues(new FunctionGroupUpdate()
                .name(jobRole.getName())
                .description(jobRole.getDescription())
                .validFrom(jobRole.getValidFrom())
                .validUntil(jobRole.getValidUntil())
                .permissions(accessGroupMapper.toUpdate(jobRole.getFunctionGroups()))
                .metadata(jobRole.getMetadata())
            );

        var batchRequest = List.of(putRequestBody);

        if (isEmptyFunctionName(batchRequest)) {
            log.warn("Functions to Update do not contain functionName(it's required): {}", batchRequest);
            return Mono.just(jobRole);
        }
        log.debug("Function to Update: {}", Collections.singletonList(putRequestBody));

        return functionGroupIntegrationApi.batchUpdateFunctionGroups(batchRequest)
            .doOnError(WebClientResponseException.BadRequest.class, badRequest -> handleError(jobRole, badRequest))
            .onErrorResume(WebClientResponseException.class, badRequest -> {
                streamTask.error(JOB_ROLE, "ingest-reference-job-role", FAILED, streamTask.getName(), null, badRequest,
                    badRequest.getResponseBodyAsString(), "Failed to setup Job Role" + jobRole.getName());
                return Mono.error(new StreamTaskException(streamTask, badRequest,
                    "Failed to setup Job Role: " + jobRole.getName() + " Response: "
                        + badRequest.getResponseBodyAsString()));
            })
            .collectList()
            .flatMap(idItems -> {
                if (!CollectionUtils.isEmpty(idItems) && idItems.getFirst().getResourceId() != null) {
                    com.backbase.accesscontrol.functiongroup.api.integration.v1.model.BatchResponseItemExtended item = idItems.get(
                        0);
                    if (!item.getStatus().equals(StatusEnum.HTTP_STATUS_OK)) {
                        streamTask.error(JOB_ROLE, "ingest-reference-job-role", FAILED,
                            item.getExternalServiceAgreementId(), item.getResourceId(),
                            "Failed setting up Job Role: %s - status: %s, errors: %s",
                            jobRole.getName(), item.getStatus(), item.getErrors());
                        return Mono.error(
                            new StreamTaskException(streamTask, "Failed to setup Job Role: " + jobRole.getName()
                                + " - status: " + item.getStatus() + ", errors: " + item.getErrors()));
                    }
                    jobRole.setId(idItems.getFirst().getResourceId());
                }
                return Mono.just(jobRole);
            });
    }

    private Mono<List<com.backbase.accesscontrol.functiongroup.api.integration.v1.model.BatchResponseItemExtended>> updateBatchBusinessFunctionGroup(
        StreamTask streamTask, ServiceAgreement serviceAgreement, List<BusinessFunctionGroup> existingBusinessGroups) {

        log.info("Start Job Role updating: {}",
            existingBusinessGroups.stream().map(BusinessFunctionGroup::getName).collect(Collectors.toList()));

        streamTask.info(FUNCTION_GROUP, SETUP_FUNCTION_GROUP, "update", serviceAgreement.getExternalId(), null,
            "Update business function groups for service agreement: %s", serviceAgreement.getName());

        List<FunctionGroupBatchPutItem> presentationFunctionGroupPutRequestBody =
            existingBusinessGroups.stream()
                .filter(businessFunctionGroup -> !businessFunctionGroup.getType().equals(TypeEnum.TEMPLATE))
                .map(bfg -> new FunctionGroupBatchPutItem()
                    .identifier(new FunctionGroupNameIdentifier().name(bfg.getName())
                        .serviceAgreementExternalId(serviceAgreement.getExternalId()))
                    .newValues(new FunctionGroupUpdate()
                        .name(bfg.getName())
                        .description(Optional.ofNullable(bfg.getDescription()).orElse(bfg.getName()))
                        .permissions(accessGroupMapper.toUpdate(bfg))
                    ))
                .collect(Collectors.toList());

        if (isEmptyFunctionName(presentationFunctionGroupPutRequestBody)) {
            log.warn("Functions to Update doesn't contain functionName(it's required): {}",
                presentationFunctionGroupPutRequestBody);
            return Mono.just(Collections.emptyList());
        }
        log.debug("Functions to Update: {}", presentationFunctionGroupPutRequestBody);

        return Flux.fromIterable(partitionList(presentationFunctionGroupPutRequestBody, 1000))
            //the api does not support more than 1000 items in batch
            .flatMap(batch -> batchUpdateFunctionGroups(streamTask, batch))
            .flatMap(Flux::fromIterable)
            .collectList();
    }

    private Mono<List<BatchResponseItemExtended>> batchUpdateFunctionGroups(StreamTask streamTask,
        List<FunctionGroupBatchPutItem> presentationFunctionGroupPutRequestBody) {
        return functionGroupIntegrationApi.batchUpdateFunctionGroups(presentationFunctionGroupPutRequestBody)
            .doOnError(WebClientResponseException.BadRequest.class, this::handleError)
            .onErrorResume(WebClientResponseException.class, badRequest -> {
                streamTask
                    .error(FUNCTION_GROUP, "update-function-groups", FAILED, streamTask.getName(), null, badRequest,
                        badRequest.getResponseBodyAsString(), "Failed to update Business Function Group");
                return Mono.error(new StreamTaskException(streamTask, badRequest,
                    "Failed to update Business Function Group: " + badRequest.getResponseBodyAsString()));
            })
            .collectList();
    }

    private Flux<FunctionGroupItem> getAllFunctionGroups(Collection<String> functionGroupIds) {
        return Flux.fromIterable(partitionList(new ArrayList<>(functionGroupIds), 1000))
            //the api does not support more than 1000 items in batch
            .flatMap(ids -> fetchFunctionGroups(new HashSet<>(ids)));
    }

    private Flux<FunctionGroupItem> fetchFunctionGroups(Collection<String> functionGroupIds) {
        return functionGroupServiceApi.bulkSearchFunctionGroups(new HashSet<>(functionGroupIds))
            .map(GetFunctionGroups::getFunctionGroups)
            .flatMapMany(Flux::fromIterable);
    }

    private Flux<DataGroup> getAllDataGroups(Collection<String> dataGroupIds) {
        return Flux.fromIterable(partitionList(new ArrayList<>(dataGroupIds), 1000))
            //the api does not support more than 1000 items in batch
            .flatMap(ids -> fetchDataGroups(new HashSet<>(ids)));
    }

    private Flux<DataGroup> fetchDataGroups(Collection<String> dataGroupIds) {
        return dataGroupServiceApi.bulkSearchDataGroups(
                new BulkSearchDataGroupsRequestBody().ids(new HashSet<>(dataGroupIds)).size(dataGroupIds.size())
                    .types(null).itemIds(null) //the generated model has default empty sets which brake the validation...
            )
            .map(GetDataGroups::getDataGroups)
            .flatMapMany(Flux::fromIterable);
    }

    public static <T> List<List<T>> partitionList(List<T> list, int size) {
        List<List<T>> partitions = new ArrayList<>();
        for (int i = 0; i < list.size(); i += size) {
            partitions.add(list.subList(i, Math.min(i + size, list.size())));
        }
        return partitions;
    }

    private boolean isEmptyFunctionName(List<FunctionGroupBatchPutItem> putRequestBodies) {
        return putRequestBodies.stream()
            .map(FunctionGroupBatchPutItem::getNewValues)
            .filter(Objects::nonNull)
            .map(FunctionGroupUpdate::getPermissions)
            .filter(Objects::nonNull)
            .flatMap(Collection::stream)
            .map(com.backbase.accesscontrol.functiongroup.api.integration.v1.model.Permission::getBusinessFunctionName)
            .anyMatch(Predicate.not(StringUtils::hasText));
    }

    /**
     * Retrieves the list of Service Agreements associated with a user by their internal ID.
     *
     * @param userInternalId the internal ID of the user
     * @return a Mono emitting a list of Service Agreements
     */
    public Mono<List<ServiceAgreement>> getUserContextsByUserId(String userInternalId) {
        log.debug("Getting Service Agreement for: {}", userInternalId);
        return fetchUserContexts(userInternalId)
            .flatMapIterable(
                com.backbase.accesscontrol.usercontext.api.service.v1.model.GetContexts::getContextServiceAgreements)
            .map(accessGroupMapper::toStream)
            .collectList()
            .doOnNext(serviceAgreements ->
                log.debug("[{}] Service Agreements found for user: {}", serviceAgreements.size(), userInternalId)
            )
            .onErrorResume(WebClientResponseException.class, e -> {
                log.error("Failed to fetch service agreement by user internal id: {}", e.getResponseBodyAsString(), e);
                return Mono.error(e);
            });
    }

    private Flux<com.backbase.accesscontrol.usercontext.api.service.v1.model.GetContexts> fetchUserContexts(
        String userInternalId) {
        var currentPage = new AtomicInteger(0);
        var pageSize = accessControlProperties.getUserContextPageSize();
        return userContextApi.getUserContexts(userInternalId, null, currentPage.get(), pageSize)
            .expand(response -> {
                var totalPagesCalculated = (int) Math.ceil((double) response.getTotalCount() / pageSize);
                if (currentPage.incrementAndGet() >= totalPagesCalculated) {
                    return Mono.empty();
                }
                return userContextApi.getUserContexts(userInternalId, null, currentPage.get(), pageSize);
            });
    }

    @NotNull
    private Flux<FunctionGroupItem> getFunctionGroups(StreamTask streamTask, ServiceAgreement serviceAgreement) {
        return functionGroupServiceApi.getFunctionGroups(serviceAgreement.getInternalId())
            .onErrorResume(WebClientResponseException.class, e -> {
                log.error("Failed to get Function Groups for Service Agreement: {} Response: {}",
                    serviceAgreement.getExternalId(), e.getResponseBodyAsString());
                streamTask.error(FUNCTION_GROUP, SETUP_FUNCTION_GROUP, "failed", serviceAgreement.getExternalId(),
                    serviceAgreement.getInternalId(),
                    "Failed to get function groups for Service Agreement: " + serviceAgreement.getInternalId());
                return Mono.error(new StreamTaskException(streamTask, e,
                    "Failed to get function groups for Service Agreement: " + serviceAgreement.getInternalId()));
            })
            .map(GetFunctionGroups::getFunctionGroups)
            .switchIfEmpty(Mono.just(Collections.emptyList()))
            .flatMapIterable(Function.identity());
    }

    private void handleError(WebClientResponseException badRequest) {
        log.warn("Error executing request: [{}] {}", badRequest.getStatusText(),
            badRequest.getResponseBodyAsString());
    }

    private void handleError(BusinessFunctionGroup businessFunctionGroup, WebClientResponseException badRequest) {
        log.warn("Failed to create function group: {} Response: {}", businessFunctionGroup,
            badRequest.getResponseBodyAsString());
    }

    private void handleError(JobRole jobRole, WebClientResponseException badRequest) {
        log.warn("Failed to create job role: {} Response: {}", jobRole, badRequest.getResponseBodyAsString());
    }

    @Data
    @RequiredArgsConstructor
    @AllArgsConstructor
    private static final class UserWithPermissions {

        private final User user;
        private final ServiceAgreement serviceAgreement;
        private List<UserAssignedFunctionGroup> permissionItems = new ArrayList<>();
    }

    @Data
    @Accessors(chain = true)
    private static class UserAssignedFunctionGroup {

        private String functionGroupId;
        private String functionGroupName;
        private String serviceAgreementId;
        private String serviceAgreementExternalId;
        private List<UserAssignedDataGroup> dataGroups;
    }

    @Data
    @Accessors(chain = true)
    private static class UserAssignedDataGroup {

        private String dataGroupId;
        private String dataGroupName;
        private String serviceAgreementExternalId;
        private String dataGroupType;
    }
}
