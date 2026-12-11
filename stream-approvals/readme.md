# Approvals Ingestion SAGA

This is not idempotent implementation!!!
 - due to lack of service-api
 - The request for improvement has being created

```
bootstrap:
  approvals:
    - name: 4 eye approval policy
        approvalTypes:
          - name: Supervisor
            description: Supervisor approval level
            rank: 1
          - name: HelpDesk
            description: Digital helpdesk and Operations User
            rank: 2
        policies:
          - name: 4 eye policy
            description: Policy that requires approval from supervisor
            expression:
              operator: or
              operands:
                - approvalTypeName: Supervisor
                  count: 1
                - approvalTypeName: HelpDesk
                  count: 2
        policyAssignments:
          - externalServiceAgreementId: sa_coutts-bank
            policyAssignmentItems:
              - functions:
                  - Assign Permissions
                bounds:
                  - policyName: 4 eye policy
              - functions:
                  - Manage Data Groups
                bounds:
                  - policyName: 4 eye policy
            approvalTypeAssignments:
              - approvalTypeName: Supervisor
                jobProfileName: SUUS
              - approvalTypeName: HelpDesk
                jobProfileName: Digital helpdesk and Operations User
```

## Expression-based policies

`expression` is the preferred way to define a policy. `items` and `logicalItems` are deprecated and will be removed in
a future major version; policies that use them keep working, through Service API v2, until then.

`items` and `logicalItems` describe an OR of AND groups: `items` are combined with AND, and `logicalItems` combines
its groups with OR and the `items` in each group with AND. An `expression` can describe the same, and also sequential
approvals with `then` (one group approves first, then the next) and nested expressions such as `(A or B) and C`.
Policies with an `expression` are created through the Approval Management Service API
(`POST /service-api/v1/approvals/management/policies`); all other policies keep using Service API v2. A policy without
`expression`, `items` and `logicalItems` requires no approvals.

An expression is a tree of nodes. Each node is either:

- an operator node: `operator` (`and`, `or` or `then`) and at least two `operands`;
- a unit node: `approvalTypeName` (or `approvalTypeId`) and `count`.

```
        policies:
          - name: Supervisor or HelpDesk, then Manager
            description: Supervisor or HelpDesk approves first, then Manager
            expression:
              operator: then
              operands:
                - operator: or
                  operands:
                    - approvalTypeName: Supervisor
                      count: 1
                    - approvalTypeName: HelpDesk
                      count: 1
                - approvalTypeName: Manager
                  count: 1
```

Stream rejects, before any remote call:

- a policy with an `expression` and non-empty `items` or `logicalItems`;
- an empty node, or a node with both an `operator` and an approval type, or with neither;
- an operator with fewer than two `operands`, or with a `count`;
- a unit with `operands`, without `count`, or with a `count` below 1;
- a `scope` other than `SYSTEM` or `LOCAL`, or `LOCAL` without a `serviceAgreementId`.

Approval-service validates the rest. It also rejects an `expression` that is equivalent to an existing policy in the
same scope, which Service API v2 allows; keep this in mind when converting `items` and `logicalItems`.

### Sequential approvals in approval-service

Two approval-service properties control policies with `then`:

- `backbase.approvals.sequential.enabled`: whether such policies can be created. When it is `false`, creating one
  fails with `approval.api.CreatePolicy.SequentialPolicyRequiresSequentialEnabled`.
- `backbase.approvals.sequential.business-functions`: the business function names, matched case-insensitively, that
  such policies can be assigned to. Assigning one to any other function fails with
  `approval.api.PolicyAssignmentInvalidSequentialResource`.

Up to approval-service 9.1.1 the defaults are `false` and an empty list. From 9.1.2 sequential approvals are enabled
by default for a list of business functions such as `Assign Permissions` and `Manage Limits`; payment functions are
not in it. Setting the list replaces the default:

```
backbase:
  approvals:
    sequential:
      enabled: true
      business-functions: Assign Permissions, Manage Limits
```
