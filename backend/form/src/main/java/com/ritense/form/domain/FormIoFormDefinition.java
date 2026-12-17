/*
 * Copyright 2015-2026 Ritense BV, the Netherlands.
 *
 * Licensed under EUPL, Version 1.2 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * https://joinup.ec.europa.eu/collection/eupl/eupl-text-eupl-12
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" basis,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.ritense.form.domain;

import static com.ritense.valtimo.contract.utils.AssertionConcern.assertArgumentLength;
import com.ritense.valtimo.contract.json.JsonNodes;
import static com.ritense.valtimo.contract.utils.AssertionConcern.assertArgumentNotNull;
import static com.ritense.valtimo.contract.utils.AssertionConcern.assertStateTrue;

import com.fasterxml.jackson.annotation.JsonIgnore;
import tools.jackson.core.JsonPointer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.JsonNodeFactory;
import tools.jackson.databind.node.JsonNodeType;
import tools.jackson.databind.node.ObjectNode;
import tools.jackson.databind.node.StringNode;
import com.ritense.document.domain.patch.JsonPatchService;
import com.ritense.form.autoconfigure.FormAutoConfiguration;
import com.ritense.form.domain.event.FormRegisteredEvent;
import com.ritense.form.domain.exception.FormDefinitionParsingException;
import com.ritense.valtimo.contract.buildingblock.BuildingBlockDefinitionId;
import com.ritense.valtimo.contract.case_.CaseDefinitionId;
import com.ritense.valtimo.contract.json.MapperSingleton;
import com.ritense.valtimo.contract.json.patch.JsonPatchBuilder;
import jakarta.annotation.Nullable;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.jetbrains.annotations.NotNull;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.AbstractAggregateRoot;
import org.springframework.data.domain.Persistable;

@Entity
@Table(name = "form_io_form_definition")
public class FormIoFormDefinition extends AbstractAggregateRoot<FormIoFormDefinition>
    implements FormDefinition, Persistable<UUID> {

    private static final Logger logger = LoggerFactory.getLogger(FormIoFormDefinition.class);
    public static final String JSON_POINTER_DELIMITER = "/";

    @Deprecated(since = "11.0", forRemoval = true)
    public static final String JSON_PATH_DELIMITER = JSON_POINTER_DELIMITER;
    public static final String PROPERTY_KEY = "key";
    public static final String COMPONENTS_KEY = "components";
    public static final String TYPE_KEY = "type";
    public static final String DEFAULT_VALUE_FIELD = "defaultValue";
    public static final String PROCESS_VAR_PREFIX = "pv";
    public static final String EXTERNAL_FORM_FIELD_TYPE_SEPARATOR = ":";
    public static final String LEGACY_EXTERNAL_FORM_FIELD_TYPE_SEPARATOR = ".";
    public static final String DISABLED_KEY = "disabled";
    public static final String PREFILL_KEY = "prefill";
    private static final String PROPERTY_ATTRIBUTES = "attributes";
    private static final String PROPERTY_TESTID = "data-testid";

    public static final String PROPERTIES_CONTAINER_POINTER = "/properties/container";
    public static final String SOURCE_KEY_POINTER = "/properties/sourceKey";
    public static final String TARGET_KEY_POINTER = "/properties/targetKey";

    public static final Predicate<JsonNode> HAS_PREFILL_ENABLED = objectNode ->
        !objectNode.has(PREFILL_KEY) || JsonNodes.asBooleanLenient(objectNode.get(PREFILL_KEY));

    public static final Predicate<JsonNode> NOT_IGNORED = objectNode ->
        !(
            FormAutoConfiguration.isIgnoreDisabledFields()
                && objectNode.has(DISABLED_KEY)
                && JsonNodes.asBooleanLenient(objectNode.get(DISABLED_KEY))
        );

    public static final Set<String> DISPLAY_ONLY_COMPONENT_TYPES = Set.of(
        "valtimo-mail-preview",
        "valtimo-document-preview"
    );

    public static final Predicate<JsonNode> SUBMITTABLE = objectNode ->
        !(
            objectNode.has(TYPE_KEY)
                && DISPLAY_ONLY_COMPONENT_TYPES.contains(JsonNodes.asTextLenient(objectNode.get(TYPE_KEY)))
        );

    // TODO: Do we want to remove the UUID and instead have a composite ID of formDefinition and caseDefinitionId?
    @Id
    @Column(name = "id", updatable = false)
    private UUID id;

    @Column(name = "name", columnDefinition = "VARCHAR(255)")
    private String name;

    @Column(name = "form_definition", columnDefinition = "json", nullable = false)
    @JdbcTypeCode(SqlTypes.JSON)
    private String formDefinition;

    @Embedded
    @Nullable
    private FormDefinitionBlueprintId blueprintId;

    @Column(name = "read_only", columnDefinition = "BIT")
    private Boolean readOnly = false;

    @Transient
    private JsonNode workingCopy = null;

    @Transient
    private boolean isNew = false;

    @Transient
    private boolean isWriting = false;

    public FormIoFormDefinition(
        final UUID id,
        final String name,
        final String formDefinition,
        @Nullable final FormDefinitionBlueprintId blueprintId,
        final Boolean isReadOnly
    ) {
        assertArgumentNotNull(id, "id is required");
        assertArgumentNotNull(name, "name is required");
        assertArgumentLength(name, 255, "name max length is 255");
        assertArgumentNotNull(formDefinition, "formDefinition is required");
        this.id = id;
        this.name = name;
        this.blueprintId = blueprintId;
        setFormDefinition(formDefinition);
        setReadOnly(isReadOnly);
        this.isNew = true;
        registerEvent(new FormRegisteredEvent(id, name));
    }

    protected FormIoFormDefinition() {
    }

    /**
     * @deprecated Use the constructor with FormDefinitionBlueprintId instead
     */
    @Deprecated(since = "13.14", forRemoval = true)
    public static FormIoFormDefinition forCase(
        final UUID id,
        final String name,
        final String formDefinition,
        @Nullable final CaseDefinitionId caseDefinitionId,
        final Boolean isReadOnly
    ) {
        return new FormIoFormDefinition(
            id,
            name,
            formDefinition,
            caseDefinitionId != null ? FormDefinitionBlueprintId.forCase(caseDefinitionId) : null,
            isReadOnly
        );
    }

    public void setReadOnly(Boolean value) {
        if (value != null) {
            this.readOnly = value;
        }
    }

    @Override
    public void changeName(final String name) {
        assertArgumentNotNull(name, "name is required");
        assertStateTrue(readOnly.equals(false) || this.isWriting, "Cannot modify a readonly form");
        if (!this.name.equals(name)) {
            this.name = name;
        }
    }

    @Override
    public void changeDefinition(final String definition) {
        assertArgumentNotNull(definition, "definition is required");
        assertStateTrue(readOnly.equals(false) || this.isWriting, "Cannot modify a readonly form");
        if (!this.formDefinition.equals(definition)) {
            setFormDefinition(definition);
        }
    }

    public void isWriting() {
        this.isWriting = true;
    }

    public void doneWriting() {
        this.isWriting = false;
    }

    @Override
    public FormIoFormDefinition preFill(final JsonNode content) {
        getInputFields().stream()
            .filter(HAS_PREFILL_ENABLED)
            .forEach(field -> fill(field, content));

        return this;
    }

    @Override
    public void preFill(@NotNull Map<String, ?> valueMap) {
        getInputFields().stream()
            .filter(HAS_PREFILL_ENABLED)
            .forEach(fieldNode -> {
                String fieldKey = getFieldKey(fieldNode);
                Object value = valueMap.get(fieldKey);
                if (value != null) {
                    JsonNode valueNode = MapperSingleton.get().valueToTree(value);
                    setDefaultValueField(fieldNode, valueNode);
                }
            });
    }

    public FormDefinition preFillWith(final String prefix, final Map<String, Object> variableMap) {
        JsonNode rootNode = JsonNodeFactory.instance.objectNode();
        JsonPatchBuilder jsonPatchBuilder = new JsonPatchBuilder();

        for (var entry : variableMap.entrySet()) {
            JsonPointer jsonPointer = toJsonPointer(entry.getKey());
            JsonNode valueNode = MapperSingleton.get().valueToTree(entry.getValue());
            jsonPatchBuilder.addJsonNodeValue(rootNode, jsonPointer, valueNode);
        }

        JsonPatchService.apply(jsonPatchBuilder.build().toJson(), rootNode);

        if (prefix != null) {
            var newRootNode = JsonNodeFactory.instance.objectNode();
            newRootNode.set(prefix, rootNode);
            rootNode = newRootNode;
        }
        return preFill(rootNode);
    }

    public List<String> extractProcessVarNames() {
        return getInputFields().stream()
            .map(FormIoFormDefinition::getProcessVar)
            .filter(Optional::isPresent)
            .map(Optional::get)
            .map(ContentItem::getName)
            .toList();
    }

    public List<JsonPointer> extractProcessVarJsonPointers() {
        return getInputFields().stream()
            .map(FormIoFormDefinition::getProcessVar)
            .filter(Optional::isPresent)
            .map(Optional::get)
            .map(ContentItem::getJsonPointer)
            .map(JsonPointer::tail)
            .toList();
    }

    public Map<String, List<ExternalContentItem>> buildExternalFormFieldsMap() {
        return buildExternalFormFieldsMapFiltered(null);
    }

    public Map<String, List<ExternalContentItem>> buildExternalFormFieldsMapForSubmission() {
        return buildExternalFormFieldsMapFiltered(NOT_IGNORED);
    }

    public Map<String, List<ExternalContentItem>> buildExternalFormFieldsMapFiltered(
        @Nullable Predicate<JsonNode> predicate
    ) {
        var map = new HashMap<String, List<ExternalContentItem>>();
        getInputFields()
            .stream()
            .filter(field -> predicate == null || predicate.test(field))
            .forEach(field -> getExternalFormField(field)
                .ifPresent(externalContentItem ->
                    map.computeIfAbsent(
                        externalContentItem.externalFormFieldType.toLowerCase(),
                        externalFormFieldType -> new ArrayList<>()
                    ).add(externalContentItem)
                )
            );
        return map;
    }

    public Map<String, Object> extractProcessVars(JsonNode formData) {
        final Map<String, Object> processVarFormData = new HashMap<>();
        getInputFields()
            .stream()
            .filter(NOT_IGNORED)
            .forEach(field -> getProcessVar(field)
                .ifPresent(contentItem -> getValueBy(formData, contentItem.getJsonPointer())
                    .ifPresent(valueNode -> processVarFormData.put(
                        contentItem.getName(),
                        extractNodeValue(valueNode)
                    ))
                ));
        return processVarFormData;
    }

    @Override
    public UUID getId() {
        return id;
    }

    @Override
    public String getName() {
        return name;
    }

    @Override
    public JsonNode getFormDefinition() {
        return asJson();
    }

    @Override
    public boolean isReadOnly() {
        return readOnly;
    }

    public Optional<FormDefinitionBlueprintId> getBlueprintId() {
        return Optional.ofNullable(blueprintId);
    }

    public Optional<CaseDefinitionId> getCaseDefinitionId() {
        return Optional.ofNullable(blueprintId != null ? blueprintId.asCaseDefinitionId() : null);
    }

    public Optional<BuildingBlockDefinitionId> getBuildingBlockDefinitionId() {
        return Optional.ofNullable(blueprintId != null ? blueprintId.asBuildingBlockDefinitionId() : null);
    }

    public JsonNode asJson() {
        if (this.workingCopy == null) {
            try {
                this.workingCopy = MapperSingleton.INSTANCE.get().readTree(formDefinition);
            } catch (Exception e) {
                throw new FormDefinitionParsingException(e);
            }
        }

        appendFieldIds(workingCopy);

        return this.workingCopy;
    }

    private void appendFieldIds(JsonNode workingCopy) {
        getInputFields(workingCopy).forEach(inputNode -> {
            var attributes = inputNode.has(PROPERTY_ATTRIBUTES) ? (ObjectNode) inputNode.get(
                PROPERTY_ATTRIBUTES) : MapperSingleton.INSTANCE.get().createObjectNode();

            inputNode.putIfAbsent(PROPERTY_ATTRIBUTES, attributes);
            attributes.putIfAbsent(PROPERTY_TESTID, new StringNode(name + "-" + JsonNodes.asTextLenient(inputNode.get(PROPERTY_KEY))));
        });
    }

    public Optional<ContentItem> getDocumentContentVar(JsonNode field) {
        return getDocumentContentVarStatic(field);
    }

    private static Optional<ContentItem> getDocumentContentVarStatic(JsonNode field) {
        if (isDocumentContentVar(field)) {
            String key = getFieldKey(field);
            if (!key.isEmpty() && !key.startsWith(PROCESS_VAR_PREFIX)) {
                String jsonPointerExpr = key.replace(".", "/");
                jsonPointerExpr = JSON_POINTER_DELIMITER + jsonPointerExpr;
                String propertyName = jsonPointerExpr;
                return buildJsonPointer(jsonPointerExpr).flatMap(
                    jsonPointer -> Optional.of(new ContentItem(propertyName, jsonPointer)));
            } else {
                return Optional.empty();
            }
        }
        return Optional.empty();
    }

    public List<ObjectNode> getDocumentMappedFields() {
        return getDocumentMappedFieldsFiltered(null);
    }

    public List<ObjectNode> getDocumentMappedFieldsForSubmission() {
        return getDocumentMappedFieldsFiltered(NOT_IGNORED);
    }

    public List<ObjectNode> getDocumentMappedFieldsFiltered(@Nullable Predicate<JsonNode> predicate) {
        final List<ObjectNode> inputFields = new LinkedList<>();
        List<ArrayNode> components = getComponentsWithInputs(this.asJson());
        components.forEach(componentsNode -> componentsNode.forEach(fieldNode -> {
            if (predicate == null || predicate.test(fieldNode) && (isDocumentContentVar(fieldNode))) {
                inputFields.add((ObjectNode) fieldNode);
            }
        }));
        return Collections.unmodifiableList(inputFields);
    }

    public JsonNode removeNonSubmittableData(JsonNode formData) {
        return removeNonSubmittableData(asJson(), formData);
    }

    public static JsonNode removeNonSubmittableData(JsonNode formDefinition, JsonNode formData) {
        final JsonNode copy = formData.deepCopy();
        removeDisplayOnlyValues(formDefinition, List.of(copy));
        return copy;
    }

    private static void removeDisplayOnlyValues(JsonNode definitionNode, List<JsonNode> scopes) {
        if (scopes.isEmpty()) {
            return;
        }
        if (definitionNode.isObject() && definitionNode.has(TYPE_KEY)) {
            final var key = getKey(definitionNode);
            if (key.isPresent() && DISPLAY_ONLY_COMPONENT_TYPES.contains(JsonNodes.asTextLenient(definitionNode.get(TYPE_KEY)))) {
                scopes.forEach(scope -> removeValueAtPath(scope, key.get()));
                return;
            }
            final JsonNode children = definitionNode.get(COMPONENTS_KEY);
            if (key.isPresent() && isInputComponent(definitionNode) && children != null && children.isArray()
                && !children.isEmpty()) {
                final var nestedScopes = new ArrayList<JsonNode>();
                scopes.forEach(scope -> resolveValues(scope, key.get()).forEach(value -> {
                    if (value.isArray()) {
                        value.forEach(row -> {
                            if (row.isObject()) {
                                nestedScopes.add(row);
                            }
                        });
                    } else if (value.isObject()) {
                        nestedScopes.add(value);
                    }
                }));
                removeDisplayOnlyValues(children, nestedScopes);
                return;
            }
        }
        if (definitionNode.isContainer()) {
            definitionNode.forEach(child -> removeDisplayOnlyValues(child, scopes));
        }
    }

    private static List<JsonNode> resolveValues(JsonNode scope, String key) {
        final var values = new ArrayList<JsonNode>();
        final JsonNode nested = scope.at(toJsonPointer(key));
        if (!nested.isMissingNode() && !nested.isNull()) {
            values.add(nested);
        }
        if (key.contains(".") && scope.isObject()) {
            final JsonNode flat = scope.get(key);
            if (flat != null && !flat.isNull()) {
                values.add(flat);
            }
        }
        return values;
    }

    private static void removeValueAtPath(JsonNode scope, String key) {
        final int lastDot = key.lastIndexOf('.');
        final JsonNode parent = lastDot < 0 ? scope : scope.at(toJsonPointer(key.substring(0, lastDot)));
        if (parent instanceof ObjectNode objectNode) {
            objectNode.remove(lastDot < 0 ? key : key.substring(lastDot + 1));
        }
        if (lastDot >= 0 && scope instanceof ObjectNode scopeObject) {
            scopeObject.remove(key);
        }
    }

    public List<ObjectNode> getInputFields() {
        return getInputFields(asJson());
    }

    public static List<ObjectNode> getInputFields(JsonNode formDefinition) {
        final List<ObjectNode> inputFields = new LinkedList<>();
        List<ArrayNode> components = getComponentsWithInputs(formDefinition);
        components.forEach(componentsNode -> componentsNode.forEach(fieldNode -> {
            if (
                (isInputComponent(fieldNode) || isTextFieldComponent(fieldNode) || isHiddenFieldComponent(fieldNode))
                && !isButtonTypeComponent(fieldNode)
            ) {
                inputFields.add((ObjectNode) fieldNode);
            }
        }));
        return Collections.unmodifiableList(inputFields);
    }

    public static Optional<String> resolveTargetKey(JsonNode field) {
        final var targetKey = getTargetKey(field);
        if (targetKey.isPresent()) {
            return targetKey;
        }
        return resolveSourceKey(field);
    }

    public static Optional<String> resolveSourceKey(JsonNode field) {
        final var sourceKey = getSourceKey(field);
        if (sourceKey.isPresent()) {
            return sourceKey;
        }
        final var fieldKey = getFieldKey(field);
        if (fieldKey.startsWith(PROCESS_VAR_PREFIX)) {
            return Optional.of(fieldKey.replaceFirst("\\.", ":"));
        }
        final var documentJsonPointer = getDocumentContentVarStatic(field);
        if (documentJsonPointer.isPresent()) {
            var docPath = documentJsonPointer.get().getName();
            var containerPath = JsonNodes.textOrNull(field.at(PROPERTIES_CONTAINER_POINTER));
            if (containerPath != null && !containerPath.isEmpty()) {
                docPath = containerPath + docPath.substring(1);
            }
            return Optional.of("doc:" + docPath);
        }
        return Optional.empty();
    }

    private void setFormDefinition(String formDefinition) {
        try {
            this.workingCopy = MapperSingleton.INSTANCE.get().readTree(formDefinition);
        } catch (Exception e) {
            throw new IllegalArgumentException("The formDefinition argument could not be parsed as JSON.", e);
        }
        this.formDefinition = formDefinition;
    }

    private void fill(ObjectNode field, JsonNode content) {
        assertArgumentNotNull(field, "field is required");
        assertArgumentNotNull(content, "content is required");
        if (getSourceKey(field).isEmpty()) { // Only prefill when the properties.sourceKey is not set
            getContentItem(field)
                .flatMap(
                    contentItem -> getValueBy(content, contentItem.getJsonPointer())
                ).ifPresent(
                    valueNode -> setDefaultValueField(field, valueNode)
                );
        }
    }

    private void setDefaultValueField(ObjectNode field, JsonNode defaultValue) {
        final var existingDefaultValue = field.get(DEFAULT_VALUE_FIELD);
        if (existingDefaultValue != null && existingDefaultValue.isObject() && defaultValue != null && defaultValue.isObject()) {
            mergeJson((ObjectNode) existingDefaultValue, (ObjectNode) defaultValue);
        } else {
            field.set(DEFAULT_VALUE_FIELD, defaultValue);
        }
    }

    private void mergeJson(ObjectNode target, ObjectNode source) {
        source.properties().forEach(property -> {
            final var existingValue = target.get(property.getKey());
            final var newValue = property.getValue();
            if (existingValue != null && existingValue.isObject() && newValue != null && newValue.isObject()) {
                mergeJson((ObjectNode) existingValue, (ObjectNode) newValue);
            } else {
                target.set(property.getKey(), newValue);
            }
        });
    }

    private Optional<? extends ContentItem> getContentItem(ObjectNode node) {
        if (isDocumentContentVar(node)) {
            return getDocumentContentVar(node);
        } else if (isProcessVar(node)) {
            return getProcessVar(node);
        } else if (isExternalFormField(node)) {
            return getExternalFormField(node);
        }
        return Optional.empty();
    }

    private static Optional<JsonPointer> buildJsonPointer(String jsonPointerExpression) {
        try {
            return Optional.of(JsonPointer.valueOf(jsonPointerExpression));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    private static Optional<ContentItem> getProcessVar(JsonNode field) {
        if (isProcessVar(field)) {
            String key = getFieldKey(field);
            String jsonPointerExpr = JSON_POINTER_DELIMITER + key.replace(".", "/");
            String processVarName = key.substring(PROCESS_VAR_PREFIX.length() + 1);
            return buildJsonPointer(jsonPointerExpr).map(
                jsonPointer -> new ContentItem(processVarName, jsonPointer));
        }
        return Optional.empty();
    }

    private static boolean isProcessVar(JsonNode field) {
        if (!field.has(PROPERTY_KEY)) {
            return false;
        }
        return getFieldKey(field).startsWith(PROCESS_VAR_PREFIX);
    }

    private static boolean isDocumentContentVar(JsonNode field) {
        if (!field.has(PROPERTY_KEY)) {
            return false;
        }
        String key = getFieldKey(field).toUpperCase();
        if (getExternalFormFieldType(field).isPresent()) {
            return false;
        }
        return !key.isEmpty() && !key.startsWith(PROCESS_VAR_PREFIX.toUpperCase());
    }

    private static Optional<ExternalContentItem> getExternalFormField(JsonNode field) {
        return getExternalFormFieldType(field).flatMap(externalFormFieldType -> {
            String fieldKey = getFieldKey(field);
            String propertyName = fieldKey.substring(
                externalFormFieldType.length() + 1); // example pv:varName -> gets varName
            String jsonPointerExpr;
            String separator;

            if (fieldKey.contains(EXTERNAL_FORM_FIELD_TYPE_SEPARATOR)) {
                jsonPointerExpr = JSON_POINTER_DELIMITER + fieldKey
                    .replace("/", "~1")
                    .replace(".", "/");
                separator = EXTERNAL_FORM_FIELD_TYPE_SEPARATOR;
            } else {
                //support for legacy dot separator (pv.varName)
                jsonPointerExpr = JSON_POINTER_DELIMITER + fieldKey.replace(
                    LEGACY_EXTERNAL_FORM_FIELD_TYPE_SEPARATOR, "/");
                separator = LEGACY_EXTERNAL_FORM_FIELD_TYPE_SEPARATOR;
            }

            return buildJsonPointer(jsonPointerExpr)
                .flatMap(jsonPointer -> Optional.of(
                        new ExternalContentItem(
                            propertyName,
                            separator,
                            jsonPointer,
                            externalFormFieldType
                        )
                    )
                );
        });
    }

    private static boolean isExternalFormField(JsonNode field) {
        return getExternalFormFieldType(field).isPresent();
    }

    private static Optional<String> getExternalFormFieldType(JsonNode field) {
        if (!field.has(PROPERTY_KEY) && !getFieldKey(field).isEmpty()) {
            return Optional.empty();
        }
        final String key = getFieldKey(field).toUpperCase();
        // Note key can be -> "ExternalFormFieldTypeName:propertyName"
        if (!(key.contains(EXTERNAL_FORM_FIELD_TYPE_SEPARATOR)
            || key.contains(LEGACY_EXTERNAL_FORM_FIELD_TYPE_SEPARATOR))) {
            return Optional.empty();
        }

        // Get prefix up to first separator
        String prefix = key.contains(EXTERNAL_FORM_FIELD_TYPE_SEPARATOR)
            ? key.substring(0, key.indexOf(EXTERNAL_FORM_FIELD_TYPE_SEPARATOR)).toLowerCase() :
            key.substring(0, key.indexOf(LEGACY_EXTERNAL_FORM_FIELD_TYPE_SEPARATOR)).toLowerCase();

        // Check if key prefix is supported by a resolver.
        final var resolvers = FormSpringContextHelper.getFormFieldDataResolver();
        for (var entry : resolvers.entrySet()) {
            if (entry.getValue().supports(prefix)) {
                return Optional.of(prefix);
            }
        }
        return Optional.empty();
    }

    private static String getFieldKey(JsonNode fieldNode) {
        return getKey(fieldNode).orElseThrow();
    }

    private static Optional<JsonNode> getValueBy(JsonNode rootNode, JsonPointer jsonPointer) {
        final JsonNode jsonNode = rootNode.at(jsonPointer);
        if (jsonNode.isMissingNode() || jsonNode.isNull()) {
            return Optional.empty();
        }
        return Optional.of(jsonNode);
    }

    private static List<ArrayNode> getComponentsWithInputs(JsonNode formDefinition) {
        if (formDefinition.has(TYPE_KEY)) {
            final var type = JsonNodes.textOrNull(formDefinition.get(TYPE_KEY));
            if (type.equals("editgrid") || type.equals("datagrid")) {
                return Collections.emptyList();
            }
        }
        final var components = new ArrayList<ArrayNode>();
        if (formDefinition.isObject()
            && (formDefinition.has(COMPONENTS_KEY))
            && formDefinition.get(COMPONENTS_KEY).isArray()
        ) {
            components.add((ArrayNode) formDefinition.get(COMPONENTS_KEY));
        }
        if (formDefinition.isContainer()) {
            for (JsonNode arrayNode : formDefinition) {
                components.addAll(getComponentsWithInputs(arrayNode));
            }
        }
        return Collections.unmodifiableList(components);
    }

    private static Object extractNodeValue(JsonNode node) {
        var nodeType = node.getNodeType();
        if (nodeType == JsonNodeType.STRING) {
            return node.textValue();
        } else if (nodeType == JsonNodeType.NUMBER) {
            return node.numberValue();
        } else if (nodeType == JsonNodeType.BOOLEAN) {
            return node.booleanValue();
        } else if (nodeType == JsonNodeType.ARRAY) {
            List<Object> values = new ArrayList<>();
            node.forEach(childNode -> values.add(extractNodeValue(childNode)));
            return values;
        } else if (nodeType == JsonNodeType.OBJECT) {
            Map<String, Object> values = new HashMap<>();
            node.properties().forEach(entry -> values.put(entry.getKey(), extractNodeValue(entry.getValue())));
            return values;
        } else {
            logger.warn("Submitted form field value to be stored in process variables is of an unsupported type");
            return null;
        }
    }

    private static boolean isButtonTypeComponent(JsonNode jsonNode) {
        return jsonNode.has("type")
            && JsonNodes.textOrNull(jsonNode.get("type")).equalsIgnoreCase("button");
    }

    public static boolean isInputComponent(JsonNode jsonNode) {
        return jsonNode.has("input")
            && JsonNodes.booleanValueLenient(jsonNode.get("input"))
            && jsonNode.has(PROPERTY_KEY);
    }

    private static boolean isTextFieldComponent(JsonNode jsonNode) {
        return jsonNode.has("type")
            && JsonNodes.textOrNull(jsonNode.get("type")).equalsIgnoreCase("textfield")
            && jsonNode.has(PROPERTY_KEY);
    }

    private static boolean isHiddenFieldComponent(JsonNode jsonNode) {
        return jsonNode.has("type")
            && JsonNodes.textOrNull(jsonNode.get("type")).equalsIgnoreCase("hidden")
            && jsonNode.has(PROPERTY_KEY);
    }

    public static Optional<String> getSourceKey(JsonNode jsonNode) {
        JsonNode sourceKeyNode = jsonNode.at(SOURCE_KEY_POINTER);
        return Optional.ofNullable(sourceKeyNode.isString() ? sourceKeyNode.textValue() : null);
    }

    public static Optional<String> getTargetKey(JsonNode jsonNode) {
        JsonNode sourceKeyNode = jsonNode.at(TARGET_KEY_POINTER);
        return Optional.ofNullable(sourceKeyNode.isString() ? sourceKeyNode.textValue() : null);
    }

    public static Optional<String> getKey(JsonNode jsonNode) {
        JsonNode keyNode = jsonNode.path(PROPERTY_KEY);
        return Optional.ofNullable(keyNode.isString() ? keyNode.textValue() : null);
    }

    private static JsonPointer toJsonPointer(String path) {
        String newPath = path;
        if (!path.startsWith("/")) {
            newPath = "/" + path;
        }
        return JsonPointer.valueOf(newPath.replace('.', '/'));
    }

    @Override
    @JsonIgnore
    public boolean isNew() {
        return isNew;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof FormIoFormDefinition that)) {
            return false;
        }

        return id.equals(that.id);
    }

    @Override
    public int hashCode() {
        return id.hashCode();
    }

    public static class ContentItem {
        private final String name;
        private final JsonPointer jsonPointer;

        public ContentItem(String name, JsonPointer jsonPointer) {
            this.name = name;
            this.jsonPointer = jsonPointer;
        }

        public String getName() {
            return name;
        }

        public JsonPointer getJsonPointer() {
            return jsonPointer;
        }

    }

    public static class ExternalContentItem extends ContentItem {

        private final String externalFormFieldType;
        private final String separator;

        public ExternalContentItem(
            String name,
            JsonPointer jsonPointer,
            String externalFormFieldType
        ) {
            this(name, LEGACY_EXTERNAL_FORM_FIELD_TYPE_SEPARATOR, jsonPointer, externalFormFieldType);
        }

        public ExternalContentItem(
            String name,
            String separator,
            JsonPointer jsonPointer,
            String externalFormFieldType
        ) {
            super(name, jsonPointer);
            this.externalFormFieldType = externalFormFieldType;
            this.separator = separator;
        }

        public String getSeparator() {
            return separator;
        }
    }

}
