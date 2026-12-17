# Configuration

{% hint style="success" %}
Available since Valtimo `13.58.0`
{% endhint %}

The Configuration tab holds values that differ per environment, such as an email address, a
number of attempts or whether a step is switched on. Processes read these values instead of
having them built in.

Each configuration has three parts:

- A **key**, the name processes use to read the value
- A **type**, which decides what kind of value processes receive
- A **default value**, which is part of the case definition

Each environment can set its own **environment value** for a key. The environment value replaces
the default value in that environment only. It is not part of the case definition, so changing it
does not require a new version.

---

## Configuring configuration

{% stepper %}
{% step %}
Expand **Admin** in the left sidebar
{% endstep %}
{% step %}
Click **Cases** under the Configuration section
{% endstep %}
{% step %}
Click a case definition to open it
{% endstep %}
{% step %}
Click the **Configuration** tab

<figure><img src="../../assets/configuration-guides/cases/configuration/01-configuration-tab-empty.png" alt="Configuration tab of a case definition without configuration"><figcaption></figcaption></figure>
{% endstep %}
{% endstepper %}

The list shows every key with the value it has in this environment:

<figure><img src="../../assets/configuration-guides/cases/configuration/05-configuration-list.png" alt="Configuration list with keys, types, values and sources"><figcaption></figcaption></figure>

| Column | Description |
|--------|-------------|
| Key | Name of the configuration |
| Type | Kind of value: text, number, yes/no or JSON |
| Value in this environment | The value processes receive in this environment. Shows **No value** when the key has neither an environment value nor a default value. |
| Source | **Environment value** when this environment has its own value, otherwise **Default value** |

### Adding a configuration

{% stepper %}
{% step %}
Click **Add configuration**
{% endstep %}
{% step %}
Fill in the key, type and default value

<figure><img src="../../assets/configuration-guides/cases/configuration/02-add-configuration-text.png" alt="Add configuration modal with a text value"><figcaption></figcaption></figure>
{% endstep %}
{% step %}
Click **Create**
{% endstep %}
{% endstepper %}

| Property | Description |
|----------|-------------|
| Key | Unique name within the case definition. Letters, digits, `.`, `_` and `-` are allowed. The key cannot be changed after creation. |
| Type | **Text**, **Number**, **Yes/no** or **JSON**. Processes receive the value as this type. |
| Default value | Optional. Used in every environment that has no environment value of its own. |

For the **JSON** type, the default value is entered in an editor. Use it for lists or grouped
settings:

<figure><img src="../../assets/configuration-guides/cases/configuration/03-add-configuration-json.png" alt="Add configuration modal with a JSON value"><figcaption></figcaption></figure>

{% hint style="info" %}
A value that does not match its type cannot be saved. For example, `abc` is not accepted as a
number.
{% endhint %}

### Setting an environment value

{% stepper %}
{% step %}
Click the row of the key
{% endstep %}
{% step %}
Enter the value for this environment

<figure><img src="../../assets/configuration-guides/cases/configuration/04-set-environment-value.png" alt="Set environment value modal"><figcaption></figcaption></figure>
{% endstep %}
{% step %}
Click **Save**
{% endstep %}
{% endstepper %}

The **Source** column now shows **Environment value**. The environment value applies to every
version of the case definition that has this key.

### Using the default value again

{% stepper %}
{% step %}
Click the row of the key, or open the overflow menu (⋮) of the row
{% endstep %}
{% step %}
Click **Use default value**

<figure><img src="../../assets/configuration-guides/cases/configuration/06-row-actions-menu.png" alt="Overflow menu of a configuration row"><figcaption></figcaption></figure>
{% endstep %}
{% step %}
Confirm by clicking **Use default value**

<figure><img src="../../assets/configuration-guides/cases/configuration/07-use-default-value-confirmation.png" alt="Use default value confirmation"><figcaption></figcaption></figure>
{% endstep %}
{% endstepper %}

The environment value is removed and processes in this environment receive the default value
again.

### Editing or deleting a configuration

{% stepper %}
{% step %}
Open the overflow menu (⋮) of the row
{% endstep %}
{% step %}
Click **Edit definition** to change the type or default value, or **Delete** to remove the key
{% endstep %}
{% endstepper %}

{% hint style="warning" %}
When you change the type of a key that has an environment value, the environment value must match
the new type. Change the environment value or use the default value first.
{% endhint %}

{% hint style="danger" %}
Deleting a key also deletes its environment value if no other version of the case definition uses
the key. This cannot be undone.
{% endhint %}

---

## Draft and finalized versions

Keys, types and default values are part of the case definition. They can only be added, edited
or deleted on a draft version. They are included when the case definition is exported.

Environment values are not part of the case definition. They can be set on any version, including
a finalized one, and are not exported.

---

## Using configuration in a process

Wherever Valtimo accepts a value reference such as `doc:`, for example in a plugin action or a
building block mapping, use `config:` followed by the key:

| Reference | Result |
|-----------|--------|
| `config:contactEmail` | The text `energietoeslag@example.com` |
| `config:maxPaymentAttempts` | The number `5` |
| `config:automaticApproval` | The yes/no value `false` |
| `config:followUpProcesses` | The JSON list, as a list |

The process always receives the value in this environment: the environment value if there is one,
otherwise the default value. A key without either gives no value.

### Reading part of a JSON value

To read one part of a JSON value, put a `/` before the key and add the path into the value, the
same way as `doc:/path`. For a key `mailSettings` with the value
`{"sender": {"name": "Gemeente Voorbeeld", "address": "noreply@example.com"}}`:

| Reference | Result |
|-----------|--------|
| `config:/mailSettings` | The whole JSON value |
| `config:/mailSettings/sender` | `{"name": "Gemeente Voorbeeld", "address": "noreply@example.com"}` |
| `config:/mailSettings/sender/address` | The text `noreply@example.com` |

Items in a JSON list are counted from `0`, so `config:/followUpProcesses/0` gives the first item.
A path that does not exist in the value gives no value.
