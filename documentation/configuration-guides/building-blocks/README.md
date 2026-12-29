# Building blocks

Building blocks are reusable configuration bundles that package processes, forms, form flows, decision tables, and
document schemas together. They allow you to create modular, versioned components that can be shared across cases or
imported into other Valtimo implementations.

This section covers:

- **[General](general.md)** — Name, description, and artwork configuration
- **[Document](document.md)** — JSON schema for building block data
- **[Migration](migration.md)** — Moving running building block instances onto a newer version
- **[Processes](processes.md)** — BPMN process definitions
- **[Forms](forms.md)** — Form definitions for user tasks
- **[Form flows](form-flows.md)** — Multi-step form wizards
- **[Decision tables](decision-tables.md)** — DMN decision tables

---

## Configuring building blocks

{% stepper %}
{% step %}
Go to **Admin** > **Building blocks**

<figure><img src="../../assets/configuration-guides/building-blocks/01-building-blocks-list.png" alt=""><figcaption>Building blocks list</figcaption></figure>
{% endstep %}
{% step %}
Click on a building block to configure it, or click **Create** to add a new one

<figure><img src="../../assets/configuration-guides/building-blocks/02-building-block-detail.png" alt=""><figcaption>Building block detail view</figcaption></figure>
{% endstep %}
{% endstepper %}

---

## Version selector

Each building block has a version tag (e.g., `1.0.0`). The version selector in the page header shows the current
version.

---

## Read-only state

When a building block version is marked as **final**, all tabs become read-only. Configuration (general information,
document schema, processes, forms, form flows, and decision tables) can no longer be modified.

To make changes, create a new draft version of the building block.

---

## Deleting a building block version

{% hint style="info" %}
Available since Valtimo 13.60.0
{% endhint %}

You can delete a building block version that was created for testing or by mistake. Both draft and final versions can
be deleted. Deleting a version also deletes its processes, decision tables, forms, form flows and document definition.
Older versions of its processes, which were replaced when a process was uploaded again, are deleted as well. Finished
runs of the version are deleted with their data. Process links in older process versions that can no longer run are
deleted too.

{% stepper %}
{% step %}
Open the building block and select the version you want to delete
{% endstep %}
{% step %}
Click **More** and choose **Delete building block**

<figure><img src="../../assets/configuration-guides/building-blocks/delete/01-delete-option.png" alt=""><figcaption>Delete option in the More menu</figcaption></figure>
{% endstep %}
{% step %}
Click **Delete** to confirm
{% endstep %}
{% endstepper %}

After the version is deleted, you return to the building blocks list.

### Building block versions that are in use

A version that is still in use cannot be deleted. Valtimo then shows what uses it. Remove these references and try
again.

| Reference         | What to do                                                                                       |
|-------------------|--------------------------------------------------------------------------------------------------|
| Case definition   | Unlink the building block version from the case definition                                       |
| Case action       | Remove the case action that starts the building block version                                    |
| Process link      | Remove the process link that calls the building block version                                    |
| Form process link | Remove the process link in another process that uses a form of the building block version        |
| Migration plan    | Remove the migration plan that adds or removes the building block version                        |
| Running instances | Let the instances finish, [migrate](migration.md) them to another version, or delete their cases |

<figure><img src="../../assets/configuration-guides/building-blocks/delete/02-delete-blocked.png" alt=""><figcaption>A building block version that is still in use</figcaption></figure>

{% hint style="warning" %}
Building block versions can only be deleted in environments where building blocks can be edited, such as development
and test environments.
{% endhint %}

---

## Import and export

Building blocks can be exported as ZIP files containing all related configuration (processes, forms, decision tables,
etc.). Use the **Upload** button on the list page to import a building block ZIP file.

---

## Linking to cases

Building blocks can be linked to cases via the case configuration. When a building block is linked to a case, its
processes become available as actions within that case context.
