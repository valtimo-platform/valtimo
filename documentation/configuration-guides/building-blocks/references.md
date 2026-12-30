# References

{% hint style="success" %}
Available since Valtimo `13.60.0`
{% endhint %}

A case or building block links to one exact version of a building block. The **References** tab of a
building block version shows every place that links to that version. **Update references**, on the
building blocks list, moves those links onto another version, so you don't have to trace and edit each case
and building block by hand.

---

## Finding the references

{% stepper %}
{% step %}
Expand **Admin** in the left sidebar
{% endstep %}
{% step %}
Click **Building blocks** under the Configuration section
{% endstep %}
{% step %}
Click a building block to open it
{% endstep %}
{% step %}
Select the version to look up
{% endstep %}
{% step %}
Click the **References** tab

<figure><img src="../../assets/configuration-guides/building-blocks/references/01-references-tab.png" alt=""><figcaption>References tab</figcaption></figure>
{% endstep %}
{% endstepper %}

The list shows direct references only. A case that uses this version through another building block is
listed under that building block's references instead.

| Column   | Description                                                                                                  |
|----------|--------------------------------------------------------------------------------------------------------------|
| Type     | **Case definition** or **Building block**: the configuration that holds the reference                        |
| Key      | The key of that case definition or building block                                                            |
| Version  | The version of that case definition or building block                                                        |
| Status   | **Draft** or **Finalized**                                                                                   |
| Location | A case action (**Actions** tab of the case definition), or the process and call activity that holds the link |
| Go to    | Opens the **Actions** tab of the case definition, or the process where the link is configured                |

---

## Updating references

**Update references** on the **Building blocks** list opens a wizard that moves the references of a
building block version onto a target version.

<figure><img src="../../assets/configuration-guides/building-blocks/references/02-building-blocks-list.png" alt=""><figcaption>Update references on the building blocks list</figcaption></figure>

{% hint style="info" %}
The wizard only changes drafts. It creates new drafts where needed, but never finalizes anything and
never changes running cases. Afterwards, review and finalize the drafts, then move existing cases with a
[case migration](../cases/migration/README.md).
{% endhint %}

The button is hidden when there are no building blocks, or when the environment does not allow
configuration changes.

### Source

Select the **Building block** and the **Source version** whose references you want to update. Only
versions that are referenced somewhere are listed. When a building block has a single referenced version,
it is selected for you.

<figure><img src="../../assets/configuration-guides/building-blocks/references/03-source-step.png" alt=""><figcaption>Selecting the source version</figcaption></figure>

### Target

Select the **Target building block** and **Target version**. The source building block is preselected.
The target can be a newer or an older version of the same building block, or a version of another
building block.

<figure><img src="../../assets/configuration-guides/building-blocks/references/04-target-step.png" alt=""><figcaption>Selecting the target version</figcaption></figure>

### References

Every reference is shown as a chain, from the case or building block at the top down to the link to this
version. Each container in the chain is marked **Draft** or **Finalized**.

<figure><img src="../../assets/configuration-guides/building-blocks/references/05-references-step.png" alt=""><figcaption>Choosing which references to update</figcaption></figure>

| Chain                              | Behaviour                                                                                                                                           |
|------------------------------------|-----------------------------------------------------------------------------------------------------------------------------------------------------|
| Drafts only                        | Selected by default. The link is updated in place; no versions are created                                                                          |
| Creates new drafts of finalized versions | Not selected by default. When selected, the wizard creates a new draft of each finalized container, based on the version in the chain, and points it to the new child version |
| Modifies existing draft            | A finalized container already has an open draft. The wizard changes that draft instead of creating a second one                                     |
| Cannot be updated                  | The chain can't be updated. The reason is shown, for example: the open draft no longer contains the link (change that draft yourself), or the target is another version of the building block that holds the link, which would make it call itself |

A container shared by several selected chains gets one new draft. Deselected chains keep using the
current version. Select at least one reference to continue.

### Input & Sync

For each selected reference, the wizard shows the **Input** and **Sync** mappings of the link as they will
be after the update, in the same layout as when you configure a building block link. Each mapping is
marked with what happens to it. A reference is marked **Configured** when no further input is needed.

<figure><img src="../../assets/configuration-guides/building-blocks/references/06-differences-step.png" alt=""><figcaption>Checking the input and sync mappings</figcaption></figure>

| Mapping status               | Meaning                                                                                                               |
|------------------------------|-----------------------------------------------------------------------------------------------------------------------|
| Unchanged                    | The mapping carries over to the target version as it is                                                              |
| Removed                      | The target version does not have the building block field of this mapping. The mapping is removed                    |
| New                          | The target version requires a field that is not mapped yet. Enter the path that feeds it, starting with `doc:` or `case:` |

When the target version uses a plugin the source did not, select a configuration under **Plugin
configurations**. Create one in plugin management first if none exists.

You cannot continue while a reference is not fully configured.

### Review

The review lists the complete change set:

- **Drafts to create**: new drafts of finalized versions, with the version they are based on
- **Drafts to modify**: existing drafts that will be changed
- **References to re-point**: every link that moves, including links higher up a chain that now point to the updated draft below them (marked **Points to updated version**)
- **References skipped**: references you deselected
- **Also updated through a shared reference**: deselected references that are updated anyway, because every change they need is already part of a selected reference

<figure><img src="../../assets/configuration-guides/building-blocks/references/07-review-step.png" alt=""><figcaption>Reviewing the changes</figcaption></figure>

Select **I have reviewed these changes and want to apply them** and click **Update references**.

If something changed after the review, for example another administrator finalized one of the drafts,
nothing is updated. The review reloads to show the changes as they would be applied now; review them
again and confirm.

### Result

The result lists the references updated directly, the drafts created and modified (with links to open
them), and the references that still point to this version.

<figure><img src="../../assets/configuration-guides/building-blocks/references/08-result.png" alt=""><figcaption>References updated</figcaption></figure>

---

## Next steps

1. Review and finalize the drafts listed in the result
2. Plan a [case migration](../cases/migration/README.md) to move existing cases onto the new versions.
   Running building blocks follow through their own [migration plans](migration.md)
