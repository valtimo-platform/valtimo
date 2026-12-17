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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.entry;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import tools.jackson.core.JsonPointer;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.JsonNodeFactory;
import tools.jackson.databind.node.ObjectNode;
import com.ritense.form.BaseTest;
import com.ritense.form.autoconfigure.FormAutoConfiguration;
import com.ritense.valtimo.contract.form.DataResolvingContext;
import com.ritense.valtimo.contract.form.FormFieldDataResolver;
import com.ritense.valtimo.contract.json.MapperSingleton;
import java.io.IOException;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationContext;

class FormIoFormDefinitionTest extends BaseTest {

    @BeforeEach
    void setUp() {
        mockSpringContextHelper();
    }

    @Test
    void getProcessVarsNames() throws IOException {
        final var formDefinition = formDefinitionOf("process-variables-form-example");
        final List<String> processVarsNames = formDefinition.extractProcessVarNames();

        assertThat(processVarsNames).hasSize(3);
        assertThat(processVarsNames).contains("firstName");
        assertThat(processVarsNames).contains("age");
        assertThat(processVarsNames).contains("isRetired");
    }

    @Test
    void shouldPreFill() throws IOException {
        final var formDefinition = formDefinitionOf("process-variables-form-example");

        var content = content(Map.of("pv", Map.of(
            "firstName", "John", "age",90, "isRetired",true
        )));

        final var formDefinitionPreFilled = formDefinition.preFill(content);

        var preFilledFormComponents = formDefinitionPreFilled.getFormDefinition().get("components");
        assertThat(preFilledFormComponents.get(0).get("defaultValue").asText()).isEqualTo("John");
        assertThat(preFilledFormComponents.get(1).get("defaultValue").asInt()).isEqualTo(90);
        assertThat(preFilledFormComponents.get(2).get("defaultValue").asBoolean()).isTrue();
    }

    @Test
    void shouldPreFillForMultiLevelKey() throws IOException {
        // Given
        Map<String, FormFieldDataResolver> resolvers = new HashMap<>();
        resolvers.put("some-bean", new FormFieldDataResolverImpl("externalPrefix"));
        ApplicationContext context = mock(ApplicationContext.class);
        FormSpringContextHelper.setContext(context);
        when(context.getBeansOfType(FormFieldDataResolver.class)).thenReturn(resolvers);
        final var formDefinition = formDefinitionOf("process-variables-multi-level-key-form-example");

        // When
        final var jsonContent = content(Map.of("externalPrefix", Map.of("person", Map.of("firstName", "John"))));
        final var formDefinitionPreFilled = formDefinition.preFill(jsonContent);

        // Then
        assertThat(
            formDefinitionPreFilled.getFormDefinition().get("components").get(0).get("defaultValue").asText()
        ).isEqualTo("John");
    }

    @Test
    void shouldPreFillForMultiLevelKeyWithPrefix() throws IOException {
        // Given
        Map<String, FormFieldDataResolver> resolvers = new HashMap<>();
        resolvers.put("some-bean", new FormFieldDataResolverImpl("externalPrefix"));
        ApplicationContext context = mock(ApplicationContext.class);
        FormSpringContextHelper.setContext(context);
        when(context.getBeansOfType(FormFieldDataResolver.class)).thenReturn(resolvers);
        final var formDefinition = formDefinitionOf("process-variables-multi-level-key-form-example");

        // When
        // Map<String, Object> content = Map.of("sensor", Map.of("person", Map.of("firstName", "John")));
        Map<String, Object> content = Map.of("person", Map.of("firstName", "John"));
        final var formDefinitionPreFilled = formDefinition.preFillWith("externalPrefix", content);

        // Then
        assertThat(
            formDefinitionPreFilled.getFormDefinition().get("components").get(0).get("defaultValue").asText()
        ).isEqualTo("John");
    }

    @Test
    void shouldPrefillWithSupportForJsonPointers() throws IOException {
        final var formDefinition = formDefinitionOf("process-variables-with-json-pointers");
        Map<String, Object> content = Map.of(
            "person", Map.of("firstName", "John"),
            "incidents", List.of(Map.of("name", "Err 123"))
        );

        final var formDefinitionPreFilled = formDefinition.preFillWith("pv", content);

        final var components = formDefinitionPreFilled.getFormDefinition().get("components");
        assertThat(components.get(0).get("defaultValue").asText()).isEqualTo("John");
        assertThat(components.get(1).get("defaultValue").asText()).isEqualTo("Err 123");
    }

    @Test
    void shouldNotEscapeHtmlAtPreFill() throws IOException {
        final var formDefinition = formDefinitionOf("process-variables-form-example");

        var content = content(Map.of("pv", Map.of("firstName", "</b>")));

        final var formDefinitionPreFilled = formDefinition.preFill(content);

        assertThat(formDefinitionPreFilled.getFormDefinition().get("components").get(0).get("defaultValue").asText()).isEqualTo("</b>");
    }

    @Test
    void shouldNotExtractProcessVarsWhenSubmissionIsEmpty() throws IOException {
        final var formDefinition = formDefinitionOf("process-variables-form-example");

        final ObjectNode formData = JsonNodeFactory.instance.objectNode();
        final ObjectNode processVarsData = JsonNodeFactory.instance.objectNode();
        processVarsData.put("firstName", "John");
        formData.set("container", processVarsData);

        final Map<String, Object> stringObjectMap = formDefinition.extractProcessVars(formData);

        assertThat(stringObjectMap).isEmpty();
    }

    @Test
    void shouldExtractProcessVarsWithoutDisabledFieldsWhenFlagIsSet() throws IOException {
        new FormAutoConfiguration(true);

        final var formDefinition = formDefinitionOf("process-variables-form-example");

        final ObjectNode formData = JsonNodeFactory.instance.objectNode();
        final ObjectNode processVarsData = JsonNodeFactory.instance.objectNode();
        processVarsData.put("firstName", "John");
        processVarsData.put("age", 90);
        processVarsData.put("isRetired", true);
        formData.set("pv", processVarsData);

        final Map<String, Object> stringObjectMap = formDefinition.extractProcessVars(formData);

        assertThat(stringObjectMap).contains(entry("firstName", "John"));
        assertThat(stringObjectMap).contains(entry("age", 90));
        assertThat(stringObjectMap).doesNotContain(entry("isRetired", true));
    }

    @Test
    void shouldExtractProcessVarsWithDisabledFieldsWhenFlagIsNotSet() throws IOException {
        new FormAutoConfiguration(false);

        final var formDefinition = formDefinitionOf("process-variables-form-example");

        final ObjectNode formData = JsonNodeFactory.instance.objectNode();
        final ObjectNode processVarsData = JsonNodeFactory.instance.objectNode();
        processVarsData.put("firstName", "John");
        processVarsData.put("age", 90);
        processVarsData.put("isRetired", true);
        formData.set("pv", processVarsData);

        final Map<String, Object> stringObjectMap = formDefinition.extractProcessVars(formData);

        assertThat(stringObjectMap).contains(entry("firstName", "John"));
        assertThat(stringObjectMap).contains(entry("age", 90));
        assertThat(stringObjectMap).contains(entry("isRetired", true));
    }

    @Test
    void shouldExtractProcessVarsArrayValue() throws IOException {
        final var formDefinition = formDefinitionOf("process-variables-form-example");

        final ObjectNode formData = JsonNodeFactory.instance.objectNode();
        final ObjectNode processVarsData = JsonNodeFactory.instance.objectNode();
        final ArrayNode arrayValue = JsonNodeFactory.instance.arrayNode();
        arrayValue.add("value1");
        arrayValue.add("value2");
        processVarsData.set("firstName", arrayValue);
        formData.set("pv", processVarsData);

        final Map<String, Object> processVars = formDefinition.extractProcessVars(formData);

        List<String> values = (List<String>) processVars.get("firstName");
        assertThat(values).containsOnly("value1", "value2");
    }

    @Test
    void shouldExtractProcessVarsArrayObject() throws IOException {
        final var formDefinition = formDefinitionOf("process-variables-upload-example");

        final var formData = MapperSingleton.get().readValue("""
          {
            "targetKeyTest":[
              {
                "id":"6214978307672477498-5693450211180459617",
                "filename":"test1.jpg",
                "sizeInBytes":1
               }
            ],
            "pv":{
              "keyTest":[
                {
                  "id":"15425449104824408296-2175695974634130529",
                  "filename":"test2.jpg",
                  "sizeInBytes":2
                }
              ]
            },
            "submit":true
          }
        """, JsonNode.class);

        final Map<String, Object> processVars = formDefinition.extractProcessVars(formData);

        assertThat(processVars.size()).isOne();
        final var values = (List<Map<String, String>>) processVars.get("keyTest");
        assertThat(values.size()).isOne();
        assertThat(values.get(0).get("filename")).isEqualTo("test2.jpg");
    }

    @Test
    void shouldResolveTargetKeyFromKeyPvProperty() throws IOException {
        final var formData = MapperSingleton.get().readValue("""
          {
              "key": "pv.uploadReceipt",
              "type": "documenten-api-file",
              "input": true,
              "label": "Upload receipt"
          }
        """, JsonNode.class);

        var targetKey = FormIoFormDefinition.resolveTargetKey(formData).orElseThrow();

        assertEquals("pv:uploadReceipt", targetKey);
    }

    @Test
    void shouldResolveNestedTargetKeyFromKeyPvProperty() throws IOException {
        final var formData = MapperSingleton.get().readValue("""
          {
              "key": "pv.person.name",
              "type": "documenten-api-file",
              "input": true,
              "label": "Upload receipt"
          }
        """, JsonNode.class);

        var targetKey = FormIoFormDefinition.resolveTargetKey(formData).orElseThrow();

        assertEquals("pv:person.name", targetKey);
    }

    @Test
    void shouldResolveTargetKeyFromKeyDocProperty() throws IOException {
        final var formData = MapperSingleton.get().readValue("""
          {
              "key": "archive.uploadReceipt",
              "type": "documenten-api-file",
              "input": true,
              "label": "Upload receipt"
          }
        """, JsonNode.class);

        var targetKey = FormIoFormDefinition.resolveTargetKey(formData).orElseThrow();

        assertEquals("doc:/archive/uploadReceipt", targetKey);
    }

    @Test
    void shouldResolveTargetKeyFromSourceKeyProperty() throws IOException {
        final var formData = MapperSingleton.get().readValue("""
          {
              "key": "key",
              "type": "documenten-api-file",
              "input": true,
              "label": "Upload receipt",
              "properties": {
                  "sourceKey": "pv:uploadReceipt"
              }
          }
        """, JsonNode.class);

        var targetKey = FormIoFormDefinition.resolveTargetKey(formData).orElseThrow();

        assertEquals("pv:uploadReceipt", targetKey);
    }

    @Test
    void shouldResolveTargetKeyFromTargetKeyProperty() throws IOException {
        final var formData = MapperSingleton.get().readValue("""
          {
              "key": "pv.key",
              "type": "documenten-api-file",
              "input": true,
              "label": "Upload receipt",
              "properties": {
                  "sourceKey": "pv:sourceKey",
                  "targetKey": "pv:uploadReceipt"
              }
          }
        """, JsonNode.class);

        var targetKey = FormIoFormDefinition.resolveTargetKey(formData).orElseThrow();

        assertEquals("pv:uploadReceipt", targetKey);
    }

    @Test
    void shouldResolveSourceKeyFromTargetKeyProperty() throws IOException {
        final var formData = MapperSingleton.get().readValue("""
          {
              "key": "pv.key",
              "type": "documenten-api-file",
              "input": true,
              "label": "Upload receipt",
              "properties": {
                  "sourceKey": "pv:sourceKey",
                  "targetKey": "pv:uploadReceipt"
              }
          }
        """, JsonNode.class);

        var sourceKey = FormIoFormDefinition.resolveSourceKey(formData).orElseThrow();

        assertEquals("pv:sourceKey", sourceKey);
    }

    @Test
    void shouldGetInputFieldsOnly() throws IOException {
        final var formDefinition = formDefinitionOf("form-example-nested-components");

        assertThat(formDefinition.getInputFields()).hasSize(7);
    }

    @Test
    void shouldGetDocumentMappedFields() throws IOException {
        final var formDefinition = formDefinitionOf("form-example-nested-components");
        var result = formDefinition.getDocumentMappedFields();
        assertThat(result).hasSize(13);
    }

    @Test
    void shouldNotRemoveDisabledFieldFromDocumentMappedFieldsWhenFlagIsEnabled() throws IOException {
        new FormAutoConfiguration(true);
        final var formDefinition = formDefinitionOf("form-example-nested-components");
        var result = formDefinition.getDocumentMappedFields();
        var disabledField = result.stream().filter(node -> node.get("key").asText().equals("disabledField")).findFirst();
        assertTrue(disabledField.isPresent());
        assertTrue(disabledField.get().get("disabled").asBoolean());
    }

    @Test
    void shouldRemoveDisabledFieldFromDocumentMappedFieldsForSubmissionWhenFlagIsEnabled() throws IOException {
        new FormAutoConfiguration(true);
        final var formDefinition = formDefinitionOf("form-example-nested-components");
        var result = formDefinition.getDocumentMappedFieldsForSubmission();
        for (ObjectNode node : result) {
            assertThat(node.toString().contains("\"disabled\":true")).isFalse();
        }
    }

    @Test
    void shouldNotRemoveDisabledFieldFromDocumentMappedFieldsWhenFlagIsDisabled() throws IOException {
        new FormAutoConfiguration(false);
        final var formDefinition = formDefinitionOf("form-example-nested-components");
        var result = formDefinition.getDocumentMappedFields();
        var disabledField = result.stream().filter(node -> node.get("key").asText().equals("disabledField")).findFirst();
        assertTrue(disabledField.isPresent());
        assertTrue(disabledField.get().get("disabled").asBoolean());
    }

    @Test
    void shouldNotRemoveDisabledFieldFromDocumentMappedFieldsForSubmissionWhenFlagIsDisabled() throws IOException {
        new FormAutoConfiguration(false);
        final var formDefinition = formDefinitionOf("form-example-nested-components");
        var result = formDefinition.getDocumentMappedFieldsForSubmission();
        var disabledField = result.stream().filter(node -> node.get("key").asText().equals("disabledField")).findFirst();
        assertTrue(disabledField.isPresent());
        assertTrue(disabledField.get().get("disabled").asBoolean());
    }

    @Test
    void shouldFindExternalFieldsWithFlagDisabled() throws IOException {
        new FormAutoConfiguration(false);

        final var formDefinition = formDefinitionOf("form-example-external-field");

        Map<String, FormFieldDataResolver> resolvers = new HashMap<>();
        resolvers.put("some-bean", new FormFieldDataResolverImpl("test"));
        resolvers.put("some-other-bean", new FormFieldDataResolverImpl("other"));
        ApplicationContext context = mock(ApplicationContext.class);
        FormSpringContextHelper.setContext(context);
        when(context.getBeansOfType(FormFieldDataResolver.class)).thenReturn(resolvers);

        Map<String, List<FormIoFormDefinition.ExternalContentItem>> externalContent
            = formDefinition.buildExternalFormFieldsMap();

        assertExampleExternalField(externalContent, true);
    }

    @Test
    void shouldFindExternalFieldsWithFlagEnabled() throws IOException {
        new FormAutoConfiguration(true);

        final var formDefinition = formDefinitionOf("form-example-external-field");

        Map<String, FormFieldDataResolver> resolvers = new HashMap<>();
        resolvers.put("some-bean", new FormFieldDataResolverImpl("test"));
        resolvers.put("some-other-bean", new FormFieldDataResolverImpl("other"));
        ApplicationContext context = mock(ApplicationContext.class);
        FormSpringContextHelper.setContext(context);
        when(context.getBeansOfType(FormFieldDataResolver.class)).thenReturn(resolvers);

        Map<String, List<FormIoFormDefinition.ExternalContentItem>> externalContent
            = formDefinition.buildExternalFormFieldsMap();

        assertExampleExternalField(externalContent, true);
    }

    @Test
    void shouldFindExternalFieldsForSubmissionWithFlagEnabled() throws IOException {
        new FormAutoConfiguration(true);

        final var formDefinition = formDefinitionOf("form-example-external-field");

        Map<String, FormFieldDataResolver> resolvers = new HashMap<>();
        resolvers.put("some-bean", new FormFieldDataResolverImpl("test"));
        resolvers.put("some-other-bean", new FormFieldDataResolverImpl("other"));
        ApplicationContext context = mock(ApplicationContext.class);
        FormSpringContextHelper.setContext(context);
        when(context.getBeansOfType(FormFieldDataResolver.class)).thenReturn(resolvers);

        Map<String, List<FormIoFormDefinition.ExternalContentItem>> externalContent
            = formDefinition.buildExternalFormFieldsMapForSubmission();

        assertExampleExternalField(externalContent, false);
    }

    @Test
    void shouldFindExternalFieldsForSubmissionWithFlagDisabled() throws IOException {
        new FormAutoConfiguration(false);

        final var formDefinition = formDefinitionOf("form-example-external-field");

        Map<String, FormFieldDataResolver> resolvers = new HashMap<>();
        resolvers.put("some-bean", new FormFieldDataResolverImpl("test"));
        resolvers.put("some-other-bean", new FormFieldDataResolverImpl("other"));
        ApplicationContext context = mock(ApplicationContext.class);
        FormSpringContextHelper.setContext(context);
        when(context.getBeansOfType(FormFieldDataResolver.class)).thenReturn(resolvers);

        Map<String, List<FormIoFormDefinition.ExternalContentItem>> externalContent
            = formDefinition.buildExternalFormFieldsMapForSubmission();

        assertExampleExternalField(externalContent, true);
    }

    @Test
    void shouldAddDataTestIdAttributeToFormDefinition() throws IOException {
        final var formDefinition = formDefinitionOf("form-with-data-testid").asJson();
        final var firstNameNode = formDefinition.get("components").get(0);

        assertEquals("form-example-person.firstName", firstNameNode.get("attributes").get("data-testid").asText());
    }

    @Test
    void shouldNotPrefillTextFieldsInsideEditGridOrDataGrid() throws IOException {
        final var formDefinition = formDefinitionOf("editgrid");

        formDefinition.preFill(MapperSingleton.get().readTree("""
            {"voornaam":"James","editGrid":[{"voornaam":"Morgan"}],"dataGrid":[{"voornaam":"Asha"}]}
        """));

        final var components = formDefinition.asJson().get("components");
        final var voornaamDefaultValue = components.get(0).get("defaultValue").asText();
        final var editGridDefaultValue = components.get(1).get("defaultValue").toString();
        final var dataGridDefaultValue = components.get(2).get("defaultValue").toString();
        final var editGridVoornaamDefaultValue = components.get(1).get("components").get(0).get("defaultValue");
        final var dataGridVoornaamDefaultValue = components.get(2).get("components").get(0).get("defaultValue");
        assertEquals("James", voornaamDefaultValue);
        assertEquals("[{\"voornaam\":\"Morgan\"}]", editGridDefaultValue);
        assertEquals("[{\"voornaam\":\"Asha\"}]", dataGridDefaultValue);
        assertNull(editGridVoornaamDefaultValue);
        assertNull(dataGridVoornaamDefaultValue);
    }

    @Test
    void shouldNotOverrideDataTestIdAttributeIfAlreadyExist() throws IOException {
        final var formDefinition = formDefinitionOf("form-with-data-testid").asJson();
        final var lastNameNode = formDefinition.get("components").get(1);

        assertEquals("custom-testid-1234567890", lastNameNode.get("attributes").get("data-testid").asText());
    }

    @Test
    void shouldMergeJsonDefaultValue() throws IOException {
        final var formDefinition = formDefinitionOf("form-example");
        formDefinition.preFill(Map.of("person.firstName", MapperSingleton.get().readTree("{\"array\":[1,2],\"nested\":{\"name\":\"John\",\"year\":\"1990\"}}")));

        formDefinition.preFill(Map.of("person.firstName", MapperSingleton.get().readTree("{\"array\":[3,4],\"nested\":{\"name\":\"Henk\"},\"newKey\":\"value\"}")));

        final var nameNodeDefaultValue = formDefinition.asJson().get("components").get(0).get("defaultValue");
        assertEquals("{\"array\":[3,4],\"nested\":{\"name\":\"Henk\",\"year\":\"1990\"},\"newKey\":\"value\"}", nameNodeDefaultValue.toString());
    }

    private void assertExampleExternalField(
        Map<String, List<FormIoFormDefinition.ExternalContentItem>> externalContent,
        boolean shouldIncludeDisabledFields
    ) {
        assertTrue(externalContent.containsKey("other"));
        List<FormIoFormDefinition.ExternalContentItem> otherItems = externalContent.get("other");
        assertEquals(1, otherItems.size());
        assertEquals(":", otherItems.get(0).getSeparator());
        assertEquals("field", otherItems.get(0).getName());
        assertEquals(JsonPointer.valueOf("/other:field"), otherItems.get(0).getJsonPointer());

        List<FormIoFormDefinition.ExternalContentItem> testItems = externalContent.get("test");
        assertEquals(shouldIncludeDisabledFields ? 3 : 2, testItems.size());

        assertEquals(":", testItems.get(0).getSeparator());
        assertEquals("lastName", testItems.get(0).getName());
        assertEquals(JsonPointer.valueOf("/test:lastName"), testItems.get(0).getJsonPointer());

        assertEquals(".", testItems.get(1).getSeparator());
        assertEquals("firstName", testItems.get(1).getName());
        assertEquals(JsonPointer.valueOf("/test/firstName"), testItems.get(1).getJsonPointer());

        if (shouldIncludeDisabledFields) {
            assertEquals(":", testItems.get(2).getSeparator());
            assertEquals("field", testItems.get(2).getName());
            assertEquals(JsonPointer.valueOf("/test:field"), testItems.get(2).getJsonPointer());
        }
    }

    public JsonNode content(Object content) throws JacksonException {
        String jsonString = MapperSingleton.INSTANCE.get().writeValueAsString(content);
        return MapperSingleton.INSTANCE.get().readTree(jsonString);
    }

    private static class FormFieldDataResolverImpl implements FormFieldDataResolver {

        private final String prefix;

        public FormFieldDataResolverImpl(String prefix) {
            this.prefix = prefix;
        }

        @Override
        public boolean supports(String externalFormFieldType) {
            return externalFormFieldType.equals(prefix);
        }

        @Override
        public Map<String, Object> get(
            DataResolvingContext dataResolvingContext,
            String... varNames
        ) {
            Map<String, Object> results = new HashMap<>();
            Arrays.stream(varNames).forEach((name) -> results.put(name, "test"));
            return results;
        }
    }

    @Test
    void removeNonSubmittableDataShouldRemoveNestedPreviews() throws JacksonException {
        final var definition = MapperSingleton.get().readTree("""
            {
              "components": [
                { "key": "top", "type": "valtimo-mail-preview", "input": true },
                { "key": "keep", "type": "textfield", "input": true },
                { "key": "container", "type": "container", "input": true, "components": [
                  { "key": "a", "type": "textfield", "input": true },
                  { "key": "p", "type": "valtimo-mail-preview", "input": true }
                ]},
                { "key": "grid", "type": "datagrid", "input": true, "components": [
                  { "key": "name", "type": "textfield", "input": true },
                  { "key": "p", "type": "valtimo-mail-preview", "input": true },
                  { "type": "panel", "components": [
                    { "type": "columns", "columns": [ { "components": [
                      { "key": "deep", "type": "valtimo-mail-preview", "input": true }
                    ]}]}
                  ]}
                ]},
                { "key": "edit", "type": "editgrid", "input": true, "components": [
                  { "key": "name", "type": "textfield", "input": true },
                  { "key": "p", "type": "valtimo-mail-preview", "input": true }
                ]},
                { "key": "doc.items", "type": "datagrid", "input": true, "components": [
                  { "key": "n", "type": "textfield", "input": true },
                  { "key": "p", "type": "valtimo-mail-preview", "input": true }
                ]}
              ]
            }
            """);
        final var data = MapperSingleton.get().readTree("""
            {
              "top": "x", "keep": "k",
              "container": { "a": "1", "p": "x" },
              "grid": [ { "name": "a", "p": "x", "deep": "x" }, { "name": "b", "p": "x", "deep": "x" } ],
              "edit": [ { "name": "a", "p": "x" } ],
              "doc": { "items": [ { "n": "a", "p": "x" } ] }
            }
            """);
        final var original = data.deepCopy();

        final var result = FormIoFormDefinition.removeNonSubmittableData(definition, data);

        assertEquals(MapperSingleton.get().readTree("""
            {
              "keep": "k",
              "container": { "a": "1" },
              "grid": [ { "name": "a" }, { "name": "b" } ],
              "edit": [ { "name": "a" } ],
              "doc": { "items": [ { "n": "a" } ] }
            }
            """), result);
        assertEquals(original, data);
    }

    @Test
    void removeNonSubmittableDataShouldRemoveDocumentPreviews() throws JacksonException {
        final var definition = MapperSingleton.get().readTree("""
            {
              "components": [
                { "key": "documentPreview", "type": "valtimo-document-preview", "input": true,
                  "properties": { "sourceKey": "pv:beschikkingUrl" } },
                { "key": "keep", "type": "textfield", "input": true },
                { "key": "grid", "type": "datagrid", "input": true, "components": [
                  { "key": "name", "type": "textfield", "input": true },
                  { "key": "preview", "type": "valtimo-document-preview", "input": true }
                ]}
              ]
            }
            """);
        final var data = MapperSingleton.get().readTree("""
            {
              "documentPreview": "/api/v1/documenten-api/plugin/files/doc/download",
              "keep": "k",
              "grid": [ { "name": "a", "preview": [ { "data": { "resourceId": "temp-1" } } ] } ]
            }
            """);

        final var result = FormIoFormDefinition.removeNonSubmittableData(definition, data);

        assertEquals(MapperSingleton.get().readTree("""
            { "keep": "k", "grid": [ { "name": "a" } ] }
            """), result);
    }

    @Test
    void removeNonSubmittableDataShouldRemoveFlatDottedKeys() throws JacksonException {
        final var definition = MapperSingleton.get().readTree("""
            {
              "components": [
                { "key": "mailPreview.top", "type": "valtimo-mail-preview", "input": true },
                { "key": "keep", "type": "textfield", "input": true },
                { "key": "mails", "type": "datagrid", "input": true, "components": [
                  { "key": "subject", "type": "textfield", "input": true },
                  { "key": "mailPreview.ontvangstbevestiging", "type": "valtimo-mail-preview", "input": true }
                ]},
                { "key": "edit", "type": "editgrid", "input": true, "components": [
                  { "key": "subject", "type": "textfield", "input": true },
                  { "key": "mailPreview.ontvangstbevestiging", "type": "valtimo-mail-preview", "input": true }
                ]},
                { "key": "doc.items", "type": "datagrid", "input": true, "components": [
                  { "key": "n", "type": "textfield", "input": true },
                  { "key": "preview", "type": "valtimo-mail-preview", "input": true }
                ]}
              ]
            }
            """);
        final var data = MapperSingleton.get().readTree("""
            {
              "mailPreview.top": "x",
              "mailPreview": { "top": "x" },
              "keep": "k",
              "mails": [
                { "subject": "a", "mailPreview.ontvangstbevestiging": "x" },
                { "subject": "b", "mailPreview": { "ontvangstbevestiging": "x" }, "mailPreview.ontvangstbevestiging": "x" }
              ],
              "edit": [ { "subject": "c", "mailPreview.ontvangstbevestiging": "x" } ],
              "doc.items": [ { "n": "a", "preview": "x" } ]
            }
            """);
        final var original = data.deepCopy();

        final var result = FormIoFormDefinition.removeNonSubmittableData(definition, data);

        assertEquals(MapperSingleton.get().readTree("""
            {
              "mailPreview": {},
              "keep": "k",
              "mails": [ { "subject": "a" }, { "subject": "b", "mailPreview": {} } ],
              "edit": [ { "subject": "c" } ],
              "doc.items": [ { "n": "a" } ]
            }
            """), result);
        assertEquals(original, data);
    }
}
