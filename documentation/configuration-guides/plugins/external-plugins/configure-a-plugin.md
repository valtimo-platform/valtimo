# Configure a plugin

Configuring (activating) a plugin creates a named configuration of a discovered plugin version:
its settings, plus the permissions accepted for it. Only configured plugins can be used in
processes, tabs, widgets, and forms.

The same plugin — even the same version — can be configured multiple times with different
settings; each configuration is independent and separately permissioned. Repeat the flow below for
each one: **Duplicate** in the row menu is not available for external plugin configurations,
because the permissions for a new configuration have to be accepted explicitly rather than copied.

{% hint style="info" %}
Configuring plugins, uploading packages and connecting integrations all require an administrator
role.
{% endhint %}

---

## Configuring a plugin

{% stepper %}
{% step %}
Expand **Admin** in the left sidebar and click **Plugins**
{% endstep %}
{% step %}
Click **Configure plugin**
{% endstep %}
{% step %}
In **Choose your plugin**, select the plugin

External plugins appear alongside embedded ones, with their logo, version, and description.

<figure><img src="../../../assets/configuration-guides/plugins/external-plugins/07b-external-plugin-tile.png" alt=""><figcaption>Choosing an external plugin</figcaption></figure>
{% endstep %}
{% step %}
In **Enter data**, name the configuration and fill in the plugin's settings

If the plugin has its own settings screen, it appears here. Otherwise Valtimo shows a standard
form with the plugin's settings. For some plugins you enter the settings as JSON instead — see
[Plugins without a settings form](#plugins-without-a-settings-form).

<figure><img src="../../../assets/configuration-guides/plugins/external-plugins/08-configure-plugin-enter-data.png" alt=""><figcaption>Enter data</figcaption></figure>
{% endstep %}
{% step %}
In **Permissions & plugins**, bind the contracts the plugin calls, if any, review everything the
plugin requests, tick **I trust this plugin and accept the requested permissions**, and click
**Save configuration**

Binding contracts is explained in [Contracts between plugins](contracts.md#binding-a-contract).

<figure><img src="../../../assets/configuration-guides/plugins/external-plugins/09-configure-plugin-permissions.png" alt=""><figcaption>Permissions</figcaption></figure>

<figure><img src="../../../assets/configuration-guides/plugins/external-plugins/09b-configure-plugin-permissions-bottom.png" alt=""><figcaption>Acceptance checkbox</figcaption></figure>
{% endstep %}
{% endstepper %}

---

## Plugins without a settings form

A plugin without a settings screen of its own gets a standard form from Valtimo. If the plugin has
settings that this form cannot show, the **Enter data** step shows a **Properties (JSON)** text area
instead, and you enter the settings as JSON.

<figure><img src="../../../assets/configuration-guides/plugins/external-plugins/22-configure-plugin-properties-json.png" alt=""><figcaption>Properties as JSON</figcaption></figure>

Valtimo checks what you enter when you save and reports a wrong property name or value. It cannot
tell you which properties the plugin expects.

{% hint style="info" %}
Ask the plugin's supplier for the property names and an example.
{% endhint %}

The same applies to an action's inputs in the process modeler — see
[External plugins in cases and processes](external-plugins-in-cases-and-processes.md#process-actions).

---

## Reviewing permissions

The permissions step is the security decision of the whole flow: everything listed becomes
available to the plugin, and nothing else ever is. It shows up to five permission sections:

| Section | Meaning |
|---------|---------|
| **Host capabilities** | Broad abilities, such as calling the Valtimo API (`gzac_api`), making outbound HTTP requests (`http_request`), storing key–value data (`kv`), writing logs (`log`), and serving data to its own screens (`frontend_data`). |
| **API endpoints** | Exactly which Valtimo API endpoints the plugin may call, with a description of each. This list bounds everything the plugin can read or change in Valtimo. |
| **Events** | The platform events the plugin will receive. |
| **External connections** | The outside addresses the plugin can connect to — and nothing else. Addresses come from the plugin package itself ("Required by the plugin") or from a URL entered in this configuration's settings. Check that you recognize each one. |
| **Pages opened in a new tab** | The pages a screen of the plugin can open in a new browser tab — and no others. Each comes from a URL you entered in this configuration's settings, so changing that setting changes the pages. A page only opens after a click in the plugin screen, and the new tab has no access to Valtimo. |

When the plugin uses or offers contracts, the step also shows **Called contracts** and
**Provided contracts** — see [Contracts between plugins](contracts.md#binding-a-contract).

{% hint style="warning" %}
Accepting is all-or-nothing and must match what the plugin declares — the request list cannot be
edited. If a plugin asks for more than it should need, do not activate it; contact the plugin's
supplier.
{% endhint %}

{% hint style="info" %}
Accepted permissions are enforced at runtime on every call, not just checked at activation. A new
plugin version that requests more permissions does not receive them until an administrator
reviews and accepts again.
{% endhint %}

---

## Editing a configuration

{% stepper %}
{% step %}
On the **Plugins** page, open the row menu (⋮) of the configuration and click **Edit**
{% endstep %}
{% step %}
Change the name, the plugin's settings, or the contract bindings

<figure><img src="../../../assets/configuration-guides/plugins/external-plugins/16-edit-configuration-modal.png" alt=""><figcaption>Edit configuration</figcaption></figure>
{% endstep %}
{% step %}
In **Permissions & plugins**, change the contract bindings if needed, review the permissions
(shown read-only) and save
{% endstep %}
{% endstepper %}

Editing changes the name, settings and contract bindings only — the accepted permissions cannot
be widened or narrowed through the edit flow. Secret values are never shown when editing; leaving a secret
field untouched keeps the stored value.

Deleting a configuration is covered in
[Manage an integration](manage-an-integration.md#deleting-configurations-and-integrations).
