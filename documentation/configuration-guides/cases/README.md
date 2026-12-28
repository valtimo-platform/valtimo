# Cases

The Cases configuration area lets you manage case definitions — the templates that define how
different types of cases behave in your Valtimo implementation. Each case definition specifies
its document structure, linked processes, forms, and how it appears to end users.

From here you can configure:

- **[General](general.md)** — Case color, case handler settings and external start form
- **[Processes](processes.md)** — BPMN process definitions linked to the case
- **[Actions](actions.md)** — Startable items (processes and building blocks) users can trigger from a case
- **[Decision tables](decision-tables.md)** — DMN decision tables for automated decisions
- **[Document](document.md)** — JSON schema defining the case's data structure
- **[Migration](migration/README.md)** — Moving running cases from an older version to a newer one
- **[Forms](forms.md)** — Form definitions available for the case
- **[Form flows](form-flows.md)** — Multi-step form sequences
- **[Tasks](tasks/README.md)** — Task list column and search field configuration
- **[Case groups](case-groups/README.md)** — Shared case lists that combine several case definitions
- **[Case list](case-list/README.md)** — End-user case list columns and search fields
- **[Case details](case-details/README.md)** — Tabs, statuses, tags, and header configuration
- **[ZGW](zgw/README.md)** — Dutch government standards integration

---

## Configuring cases

{% stepper %}
{% step %}
Expand **Admin** in the left sidebar
{% endstep %}
{% step %}
Click **Cases** under the Configuration section

<figure><img src="../../assets/configuration-guides/cases/01-admin-cases-navigation.png" alt=""><figcaption>Admin sidebar with Cases navigation</figcaption></figure>
{% endstep %}
{% step %}
Click a case row to open its configuration
{% endstep %}
{% step %}
Use the tabs to navigate between configuration areas

<figure><img src="../../assets/configuration-guides/cases/02-case-configuration-tabs.png" alt=""><figcaption>Case configuration tabs</figcaption></figure>
{% endstep %}
{% endstepper %}

The cases list shows all defined case types with their name, key, current version, and status.
Cases marked "Needs configuration" have unresolved configuration issues that should be addressed.
The **Case groups** tab next to it contains the [case groups](case-groups/README.md).

### Creating a case

To create a new case definition from scratch:

{% stepper %}
{% step %}
Click the **Create** button in the toolbar
{% endstep %}
{% step %}
Fill in the case definition details:

<figure><img src="../../assets/configuration-guides/cases/03-create-modal-empty.png" alt=""><figcaption>Create case definition modal</figcaption></figure>

- **Name** — Display name for the case definition
- **Key** — Unique identifier (auto-generated from name, can be edited)
- **Version** — Semantic version number (e.g., `1.0.0`)
- **Description** — Optional description of what this case type handles

<figure><img src="../../assets/configuration-guides/cases/04-create-modal-filled.png" alt=""><figcaption>Create case definition with filled fields</figcaption></figure>
{% endstep %}
{% step %}
Click **Save** to create the case definition
{% endstep %}
{% endstepper %}

The new case opens in draft mode, ready for configuration.

### Uploading a case

To import an existing case definition package:

{% stepper %}
{% step %}
Click the **Upload** button in the toolbar
{% endstep %}
{% step %}
Select a `.zip` file containing the case definition

<figure><img src="../../assets/configuration-guides/cases/05-upload-modal-file-select.png" alt=""><figcaption>Upload case definition file select</figcaption></figure>
{% endstep %}
{% step %}
Configure the import settings:
- Review or modify the case name and key
- Map plugin configurations if the package uses plugins
{% endstep %}
{% step %}
Click **Next** to proceed through the wizard steps
{% endstep %}
{% step %}
Click **Start upload** to import the case definition
{% endstep %}
{% endstepper %}

---

## Version management

Case definitions support versioning. The version selector in the header shows the current version
and allows switching between versions.

Click the **Version management** button to access version management options.The deployment page shows version
information and provides actions depending on the version status:

<figure><img src="../../assets/configuration-guides/cases/06-version-selector-dropdown.png" alt=""><figcaption>Version selector dropdown</figcaption></figure>

#### For published versions

- **Create draft version** — Create a new draft version based on this published version

<figure><img src="../../assets/configuration-guides/cases/10-deployment-published.png" alt=""><figcaption>Published version deployment</figcaption></figure>

#### For draft versions

- **Finalize draft** — Publish the draft version (makes it available for new cases)
- **Delete draft** — Remove the draft version

<figure><img src="../../assets/configuration-guides/cases/08-deployment-draft.png" alt=""><figcaption>Draft version deployment</figcaption></figure>

### Viewing all versions

Click **Show all versions** in the version selector to see a complete list of all versions for
the case definition. This opens a modal with a paginated table showing all versions and their
status (draft or published).

<figure><img src="../../assets/configuration-guides/cases/13-show-all-versions-modal.png" alt=""><figcaption>Show all versions modal</figcaption></figure>

{% hint style="info" %}
Most configuration changes are version-specific. When you modify a setting, it applies to the
selected version only.
{% endhint %}

### Creating a draft version

To create a new draft version from a published version:

{% stepper %}
{% step %}
Navigate to the deployment page of a published version
{% endstep %}
{% step %}
Click **Create draft version**
{% endstep %}
{% step %}
Fill in the new version details:

<figure><img src="../../assets/configuration-guides/cases/11-create-draft-modal.png" alt=""><figcaption>Create draft version modal</figcaption></figure>

- **Name** — Display name for the case definition
- **Key** — Unique identifier (cannot be changed)
- **Version** — New version number (e.g., `1.1.0`)
- **Description** — Optional description of what this version changes
  {% endstep %}
  {% step %}
  Click **Save** to create the draft
  {% endstep %}
  {% endstepper %}

The new draft version opens in edit mode, ready for configuration changes.

### Finalizing building blocks

{% hint style="info" %}
Available since Valtimo 13.60.0
{% endhint %}

A draft version can only be finalized when every building block it uses is final. This includes
building blocks used inside other building blocks. Until then, **Finalize draft** is disabled and
a warning explains why. Instead of making each building block final one by one, you can finalize
all of them at once from that warning.

{% stepper %}
{% step %}
Navigate to the deployment page of the draft version and click **Finalize building blocks** in
the warning

<figure><img src="../../assets/configuration-guides/cases/14-finalize-building-blocks-button.png" alt=""><figcaption>Finalize building blocks action in the warning of a draft version</figcaption></figure>
{% endstep %}
{% step %}
Review the building blocks that will be made final:

<figure><img src="../../assets/configuration-guides/cases/15-finalize-building-blocks-modal.png" alt=""><figcaption>Draft building blocks that will be made final</figcaption></figure>

- **Building block** — Name and key of the building block
- **Version** — The building block version that will be made final
- **Nested in** — The building block that uses it (click it to open that building block), or
  *Used directly by this case definition*
- **Also used by** — Other case definitions and building blocks that use the same version, with
  their status (draft or final)

Click the **Open in new tab** icon at the end of a row to view that building block without leaving
the window.

Building blocks that are already final are not listed and stay unchanged.
{% endstep %}
{% step %}
Click **Finalize** to confirm
{% endstep %}
{% step %}
Click **Finalize draft** to publish the draft version, as described in
[Finalizing a draft version](#finalizing-a-draft-version)
{% endstep %}
{% endstepper %}

{% hint style="warning" %}
A building block version is shared by everything that uses it. When a building block is listed
under **Also used by**, finalizing it also makes it final for those case definitions and building
blocks. They can then no longer change it, and need a new draft version of the building block
instead. Finalizing cannot be undone.
{% endhint %}

<figure><img src="../../assets/configuration-guides/cases/16-finalize-building-blocks-shared.png" alt=""><figcaption>Warning for building blocks that are also used elsewhere</figcaption></figure>

#### When building blocks cannot be finalized

Building blocks are finalized all together or not at all. If one of them cannot be finalized,
nothing is finalized and the window lists the building blocks that block it, with the reason:

- **Contains process definitions that are still in draft** — Finalize the draft process
  definitions of the building block first
- **The building block version no longer exists** — A process refers to a building block version
  that no longer exists. Fix the reference in the process
- **Contains a nested building block that cannot be finalized** — Solve the problem of that nested
  building block first

Click the name of a building block to open it and solve the problem. Then open
**Finalize building blocks** again.

If the building blocks changed after you opened the window, for example because someone else
finalized one, the window shows the updated list. Review it and confirm again.

### Finalizing a draft version

To publish a draft version:

{% hint style="info" %}
**Finalize draft** is disabled while the version uses draft building blocks. Finalize them first,
see [Finalizing building blocks](#finalizing-building-blocks).
{% endhint %}

{% stepper %}
{% step %}
Navigate to the deployment page of the draft version
{% endstep %}
{% step %}
Click **Finalize draft**
{% endstep %}
{% step %}
Review the confirmation message

<figure><img src="../../assets/configuration-guides/cases/09-finalize-confirmation.png" alt=""><figcaption>Finalize confirmation modal</figcaption></figure>
{% endstep %}
{% step %}
Click **Finalize** to publish
{% endstep %}
{% endstepper %}

{% hint style="warning" %}
After finalization, the version becomes read-only. Create a new draft to make further changes.
{% endhint %}

### Deleting a draft version

To delete a draft version:

{% stepper %}
{% step %}
Navigate to the deployment page of the draft version
{% endstep %}
{% step %}
Click **Delete draft**
{% endstep %}
{% step %}
Confirm the deletion in the modal
{% endstep %}
{% endstepper %}

{% hint style="warning" %}
Deleting a draft cannot be undone. All configuration changes in the draft will be lost.
{% endhint %}

### Setting the globally active version

The globally active version determines which version is used when creating new cases. To change it:

{% stepper %}
{% step %}
Select the version you want to activate
{% endstep %}
{% step %}
Click the **More** menu
{% endstep %}
{% step %}
Select **Set as active version**

<figure><img src="../../assets/configuration-guides/cases/12-more-menu.png" alt=""><figcaption>More menu with Set as active version option</figcaption></figure>
{% endstep %}
{% step %}
Confirm the change in the modal
{% endstep %}
{% endstepper %}

{% hint style="warning" %}
Setting an older version as globally active may affect new case creation if the older version
lacks features or fields present in newer versions.
{% endhint %}

---

## Access control

Case access is controlled through the access control system. See [Access control](../access-control/README.md) for
details on configuring permissions.

| Resource type                                        | Action      | Description                    |
|------------------------------------------------------|-------------|--------------------------------|
| `com.ritense.case_.domain.definition.CaseDefinition` | `view`      | View a case definition         |
|                                                      | `view_list` | View case definitions in lists |
