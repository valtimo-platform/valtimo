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

package com.ritense.document.service.impl;

import static com.ritense.authorization.AuthorizationContext.runWithoutAuthorization;
import static com.ritense.document.domain.search.DatabaseSearchType.BETWEEN;
import static com.ritense.document.domain.search.DatabaseSearchType.EQUAL;
import static com.ritense.document.domain.search.DatabaseSearchType.GREATER_THAN_OR_EQUAL_TO;
import static com.ritense.document.domain.search.DatabaseSearchType.IN;
import static com.ritense.document.domain.search.DatabaseSearchType.LESS_THAN_OR_EQUAL_TO;
import static com.ritense.document.domain.search.DatabaseSearchType.LIKE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import tools.jackson.core.JsonPointer;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import com.ritense.BaseIntegrationTest;
import com.ritense.document.domain.Document;
import com.ritense.valtimo.contract.blueprint.BlueprintType;
import com.ritense.document.domain.impl.JsonDocumentContent;
import com.ritense.document.domain.impl.JsonSchema;
import com.ritense.document.domain.impl.JsonSchemaDocument;
import com.ritense.document.domain.impl.JsonSchemaDocumentDefinition;
import com.ritense.document.domain.impl.JsonSchemaDocumentDefinitionId;
import com.ritense.document.domain.impl.request.NewDocumentRequest;
import com.ritense.document.domain.search.AdvancedSearchRequest;
import com.ritense.document.domain.search.AssigneeFilter;
import com.ritense.document.domain.search.SearchOperator;
import com.ritense.document.domain.search.SearchWithConfigRequest;
import com.ritense.document.domain.impl.searchfield.SearchField;
import com.ritense.document.domain.impl.searchfield.SearchFieldDataType;
import com.ritense.document.domain.impl.searchfield.SearchFieldFieldType;
import com.ritense.document.domain.impl.searchfield.SearchFieldId;
import com.ritense.document.domain.impl.searchfield.SearchFieldMatchType;
import com.ritense.document.event.DocumentsListed;
import com.ritense.document.service.result.CreateDocumentResult;
import com.ritense.outbox.domain.BaseEvent;
import com.ritense.valtimo.contract.authentication.model.ValtimoUserBuilder;
import com.ritense.valtimo.contract.case_.CaseDefinitionId;
import com.ritense.valtimo.contract.utils.RequestHelper;
import jakarta.validation.ValidationException;
import java.net.URI;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.domain.Sort.Direction;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.transaction.annotation.Transactional;

@Tag("integration")
@Transactional
class JsonSchemaDocumentSearchServiceIntTest extends BaseIntegrationTest {

    private static final String USER_ID = "a28994a3-31f9-4327-92a4-210c479d3055";
    private static final String USERNAME = "john@ritense.com";

    @Autowired
    private ObjectMapper objectMapper;

    private JsonSchemaDocumentDefinition definition;
    private CreateDocumentResult originalDocument;

    @BeforeEach
    public void beforeEach() {

        definition = definition();
        var content = new JsonDocumentContent("{\"street\": \"Funenpark\"}");

        originalDocument = runWithoutAuthorization(() -> {
            var result = documentService.createDocument(
                new NewDocumentRequest(
                    definition.id().name(),
                    definition.id().caseDefinitionId().getKey(),
                    definition.id().caseDefinitionId().getVersionTag().getVersion(),
                    content.asJson()
                )
            );
            documentService.setInternalStatus(result.resultingDocument().orElseThrow().id(), "started");
            return result;
        });

        var content2 = new JsonDocumentContent("{\"street\": \"Kalverstraat\"}");

        runWithoutAuthorization(() -> {
            var result = documentService.createDocument(
                new NewDocumentRequest(
                    definition.id().name(),
                    definition.id().caseDefinitionId().getKey(),
                    definition.id().caseDefinitionId().getVersionTag().getVersion(),
                    content2.asJson()
                )
            );
            documentService.setInternalStatus(result.resultingDocument().orElseThrow().id(), "suspended");
            return result;
        });

        runWithoutAuthorization(() -> {
            final var schema = JsonSchema.fromResourceUri(
                URI.create(String.format("config/unit-test/document/definition/noautodeploy/house_v2.schema.json")));
            documentDefinitionService.store(
                new JsonSchemaDocumentDefinition(
                    JsonSchemaDocumentDefinitionId.of(
                        "house",
                        CaseDefinitionId.of("house", "1.1.0")
                    ), schema
                )
            );

            documentService.createDocument(
                new NewDocumentRequest(
                    definition.id().name(),
                    definition.id().caseDefinitionId().getKey(),
                    definition.id().caseDefinitionId().getVersionTag().getVersion(),
                    new JsonDocumentContent("{\"street\": \"Kalverstraat\",\"place\": \"Amsterdam\"}").asJson()
                )
            );
            return null;
        });

        var user = new ValtimoUserBuilder()
            .username(USERNAME)
            .name(USERNAME)
            .email(USERNAME)
            .id(USER_ID)
            .roles(List.of(FULL_ACCESS_ROLE))
            .build();
        when(userManagementService.findByUsername(USERNAME)).thenReturn(user);
        when(userManagementService.findByUsername(USER_ID)).thenReturn(user);
        when(userManagementService.findById(USERNAME)).thenReturn(user);
        when(userManagementService.findById(USER_ID)).thenReturn(user);
        when(userManagementService.getCurrentUser()).thenReturn(user);
    }

    @Test
    @WithMockUser(username = USERNAME, authorities = FULL_ACCESS_ROLE)
    void searchShouldNotFindSearchMatch() {
        final List<SearchCriteria> searchCriteriaList = List.of(new SearchCriteria("$.street", "random"));

        SearchRequest searchRequest = new SearchRequest();
        searchRequest.setDocumentDefinitionName(definition.id().name());
        searchRequest.setOtherFilters(searchCriteriaList);

        final Page<? extends Document> page = documentSearchService.search(
            searchRequest,
            BlueprintType.CASE,
            PageRequest.of(0, 10)
        );
        assertThat(page).isNotNull();
        assertThat(page.getTotalElements()).isZero();
        assertThat(page.getTotalPages()).isZero();
    }

    @Test
    @WithMockUser(username = USERNAME, authorities = FULL_ACCESS_ROLE)
    void searchShouldFindSearchMatch() {
        final List<SearchCriteria> searchCriteriaList = List.of(new SearchCriteria("$.street", "park"));

        SearchRequest searchRequest = new SearchRequest();
        searchRequest.setDocumentDefinitionName(definition.id().name());
        searchRequest.setOtherFilters(searchCriteriaList);

        final Page<? extends Document> page = documentSearchService.search(
            searchRequest,
            BlueprintType.CASE,
            PageRequest.of(0, 10)
        );
        assertThat(page).isNotNull();
        assertThat(page.getTotalElements()).isEqualTo(1);
        assertThat(page.getTotalPages()).isEqualTo(1);
    }

    @Test
    @WithMockUser(username = USERNAME, authorities = FULL_ACCESS_ROLE)
    void searchShouldSortOnInternalStatusOrderAsc() {
        SearchRequest searchRequest = new SearchRequest();
        searchRequest.setDocumentDefinitionName(definition.id().name());

        final Page<? extends Document> page = documentSearchService.search(
            searchRequest,
            BlueprintType.CASE,
            PageRequest.of(0, 10, Sort.by("internalStatus").ascending())
        );
        assertThat(page).isNotNull();
        assertThat(page.getTotalElements()).isEqualTo(3);
        List<String> statuses = page.getContent().stream().map(Document::internalStatus).toList();
        assertThat(statuses).containsSequence("suspended", "started");
    }

    @Test
    @WithMockUser(username = USERNAME, authorities = FULL_ACCESS_ROLE)
    void searchShouldSortOnInternalStatusOrderDesc() {
        SearchRequest searchRequest = new SearchRequest();
        searchRequest.setDocumentDefinitionName(definition.id().name());

        final Page<? extends Document> page = documentSearchService.search(
            searchRequest,
            BlueprintType.CASE,
            PageRequest.of(0, 10, Sort.by("internalStatus").descending())
        );
        assertThat(page).isNotNull();
        List<String> statuses = page.getContent().stream().map(Document::internalStatus).toList();
        assertThat(statuses).containsSequence("started", "suspended");
    }

    @Test
    @WithMockUser(username = USERNAME, authorities = FULL_ACCESS_ROLE)
    void searchShouldFindMultipleSearchMatches() {
        final List<SearchCriteria> searchCriteriaList = List.of(
            new SearchCriteria("$.street", "park"),
            new SearchCriteria("$.street", "straat")
        );

        SearchRequest searchRequest = new SearchRequest();
        searchRequest.setDocumentDefinitionName(definition.id().name());
        searchRequest.setOtherFilters(searchCriteriaList);

        final Page<? extends Document> page = documentSearchService.search(
            searchRequest,
            BlueprintType.CASE,
            PageRequest.of(0, 10)
        );
        assertThat(page).isNotNull();
        assertThat(page.getTotalElements()).isEqualTo(3);
        assertThat(page.getTotalPages()).isEqualTo(1);
    }

    @Test
    @WithMockUser(username = USERNAME, authorities = FULL_ACCESS_ROLE)
    void searchShouldFindCaseInsensitive() {
        final List<SearchCriteria> searchCriteriaList = List.of(
            new SearchCriteria("$.street", "funenpark")
        );

        SearchRequest searchRequest = new SearchRequest();
        searchRequest.setDocumentDefinitionName(definition.id().name());
        searchRequest.setOtherFilters(searchCriteriaList);

        final Page<? extends Document> page = documentSearchService.search(
            searchRequest,
            BlueprintType.CASE,
            PageRequest.of(0, 10)
        );
        assertThat(page).isNotNull();
        assertThat(page.getTotalElements()).isEqualTo(1);
        assertThat(page.getTotalPages()).isEqualTo(1);
    }

    @Test
    @WithMockUser(username = USERNAME, authorities = FULL_ACCESS_ROLE)
    void searchShouldSearchThroughAllDocumentDefinitionVersions() {
        final List<SearchCriteria> searchCriteriaList = List.of(
            new SearchCriteria("$.place", "Amsterdam")
        );

        SearchRequest searchRequest = new SearchRequest();
        searchRequest.setDocumentDefinitionName(definition.id().name());
        searchRequest.setOtherFilters(searchCriteriaList);

        final Page<? extends Document> page = documentSearchService.search(
            searchRequest,
            BlueprintType.CASE,
            PageRequest.of(0, 10)
        );
        assertThat(page).isNotNull();
        assertThat(page.getTotalElements()).isEqualTo(1);
        assertThat(page.getTotalPages()).isEqualTo(1);
    }

    @Test
    @WithMockUser(username = USERNAME, authorities = FULL_ACCESS_ROLE)
    void searchShouldFindDocumentByMultipleCriteria() {
        final List<SearchCriteria> searchCriteriaList = List.of(
            new SearchCriteria("$.street", "Kalver"),
            new SearchCriteria("$.place", "Amster")
        );

        SearchRequest searchRequest = new SearchRequest();
        searchRequest.setDocumentDefinitionName(definition.id().name());
        searchRequest.setOtherFilters(searchCriteriaList);

        final Page<? extends Document> page = documentSearchService.search(
            searchRequest,
            BlueprintType.CASE,
            PageRequest.of(0, 10)
        );
        assertThat(page).isNotNull();
        assertThat(page.getTotalElements()).isEqualTo(1);
        assertThat(page.getTotalPages()).isEqualTo(1);
    }

    @Test
    @WithMockUser(username = USERNAME, authorities = FULL_ACCESS_ROLE)
    void searchShouldNotFindDocumentIfNotAllCriteriaMatch() {
        final List<SearchCriteria> searchCriteriaList = List.of(
            new SearchCriteria("$.street", "Kalver"),
            new SearchCriteria("$.place", "random")
        );

        SearchRequest searchRequest = new SearchRequest();
        searchRequest.setDocumentDefinitionName(definition.id().name());
        searchRequest.setOtherFilters(searchCriteriaList);

        final Page<? extends Document> page = documentSearchService.search(
            searchRequest,
            BlueprintType.CASE,
            PageRequest.of(0, 10)
        );
        assertThat(page).isNotNull();
        assertThat(page.getTotalElements()).isZero();
        assertThat(page.getTotalPages()).isZero();
    }

    @Test
    @WithMockUser(username = USERNAME, authorities = FULL_ACCESS_ROLE)
    void searchShouldFindDocumentByGlobalSearchFilter() {

        SearchRequest searchRequest = new SearchRequest();
        searchRequest.setDocumentDefinitionName(definition.id().name());
        searchRequest.setGlobalSearchFilter("park");

        final Page<? extends Document> page = documentSearchService.search(
            searchRequest,
            BlueprintType.CASE,
            PageRequest.of(0, 10)
        );
        assertThat(page).isNotNull();
        assertThat(page.getTotalElements()).isEqualTo(1);
        assertThat(page.getTotalPages()).isEqualTo(1);
    }

    @Test
    @WithMockUser(username = USERNAME, authorities = FULL_ACCESS_ROLE)
    void searchShouldFindDocumentBySequence() {
        SearchRequest searchRequest = new SearchRequest();
        searchRequest.setDocumentDefinitionName(definition.id().name());
        searchRequest.setSequence(originalDocument.resultingDocument().orElseThrow().sequence());

        final Page<? extends Document> page = documentSearchService.search(
            searchRequest,
            BlueprintType.CASE,
            PageRequest.of(0, 10)
        );
        assertThat(page).isNotNull();
        assertThat(page.getTotalElements()).isEqualTo(1);
        assertThat(page.getTotalPages()).isEqualTo(1);
    }

    @Test
    @WithMockUser(username = USERNAME, authorities = FULL_ACCESS_ROLE)
    void searchShouldFindDocumentByCreatedBy() {
        SearchRequest searchRequest = new SearchRequest();
        searchRequest.setDocumentDefinitionName(definition.id().name());
        searchRequest.setCreatedBy(USERNAME);

        final Page<? extends Document> page = documentSearchService.search(
            searchRequest,
            BlueprintType.CASE,
            PageRequest.of(0, 10)
        );
        assertThat(page).isNotNull();
        assertThat(page.getTotalElements()).isEqualTo(3);
        assertThat(page.getTotalPages()).isEqualTo(1);
    }

    @Test
    @WithMockUser(username = USERNAME, authorities = FULL_ACCESS_ROLE)
    void searchShouldReturnPageableData() {

        createDocument("{\"street\": \"Czaar Peterstraat\", \"number\": 7}");
        createDocument("{\"street\": \"Czaar Peterstraat\", \"number\": 8}");

        final List<SearchCriteria> searchCriteriaList = List.of(
            new SearchCriteria("$.street", "Czaar Peterstraat")
        );

        SearchRequest searchRequest = new SearchRequest();
        searchRequest.setDocumentDefinitionName(definition.id().name());
        searchRequest.setOtherFilters(searchCriteriaList);

        final Page<? extends Document> page = documentSearchService.search(
            searchRequest,
            BlueprintType.CASE,
            PageRequest.of(0, 1)
        );
        assertThat(page).isNotNull();
        assertThat(page.getSize()).isEqualTo(1);
        assertThat(page.getTotalElements()).isEqualTo(2);
        assertThat(page.getTotalPages()).isEqualTo(2);
    }

    @Test
    @WithMockUser(username = USERNAME, authorities = FULL_ACCESS_ROLE)
    void searchShouldReturnFullPages() {

        createDocument("{\"street\": \"Czaar Peterstraat 1\"}");
        createDocument("{\"street\": \"Czaar Peterstraat 2\"}");
        createDocument("{\"street\": \"Czaar Peterstraat 3\"}");
        createDocument("{\"street\": \"Czaar Peterstraat 4\"}");

        final List<SearchCriteria> searchCriteriaList = List.of(
            new SearchCriteria("$.street", "Czaar Peterstraat")
        );

        SearchRequest searchRequest = new SearchRequest();
        searchRequest.setDocumentDefinitionName(definition.id().name());
        searchRequest.setOtherFilters(searchCriteriaList);

        final Page<? extends Document> page = documentSearchService.search(
            searchRequest,
            BlueprintType.CASE,
            PageRequest.of(1, 2, Sort.by(Direction.ASC, "$.street"))
        );
        assertThat(page).isNotNull();
        assertThat(page.getSize()).isEqualTo(2);
        assertThat(page.getTotalElements()).isEqualTo(4);
        assertThat(page.getTotalPages()).isEqualTo(2);
        assertThat(page.getContent().get(0).content().asJson().findPath("street").asText()).isEqualTo(
            "Czaar Peterstraat 3");
        assertThat(page.getContent().get(1).content().asJson().findPath("street").asText()).isEqualTo(
            "Czaar Peterstraat 4");
    }

    @Test
    @WithMockUser(username = USERNAME, authorities = FULL_ACCESS_ROLE)
    void searchShouldOrderAllDocumentsByContentProperty() {

        createDocument("{\"street\": \"Alexanderkade\"}");

        final List<SearchCriteria> searchCriteriaList = List.of(
            new SearchCriteria("$.street", "park"),
            new SearchCriteria("$.street", "straat"),
            new SearchCriteria("$.street", "kade")
        );

        SearchRequest searchRequest = new SearchRequest();
        searchRequest.setDocumentDefinitionName(definition.id().name());
        searchRequest.setOtherFilters(searchCriteriaList);

        final Page<? extends Document> page = documentSearchService.search(
            searchRequest,
            BlueprintType.CASE,
            PageRequest.of(0, 10, Sort.by("$.street"))
        );
        assertThat(page).isNotNull();
        assertThat(page.getTotalElements()).isEqualTo(4);
        assertThat(page.getContent().get(0).content().asJson().findPath("street").asText()).isEqualTo("Alexanderkade");
        assertThat(page.getContent().get(1).content().asJson().findPath("street").asText()).isEqualTo("Funenpark");
        assertThat(page.getContent().get(2).content().asJson().findPath("street").asText()).isEqualTo("Kalverstraat");
        assertThat(page.getContent().get(3).content().asJson().findPath("street").asText()).isEqualTo("Kalverstraat");
    }

    @Test
    @WithMockUser(username = USERNAME, authorities = FULL_ACCESS_ROLE)
    void searchShouldOrderAllDocumentsDescendingByContentProperty() {

        createDocument("{\"street\": \"Alexanderkade\"}");

        final List<SearchCriteria> searchCriteriaList = List.of(
            new SearchCriteria("$.street", "park"),
            new SearchCriteria("$.street", "straat"),
            new SearchCriteria("$.street", "kade")
        );

        SearchRequest searchRequest = new SearchRequest();
        searchRequest.setDocumentDefinitionName(definition.id().name());
        searchRequest.setOtherFilters(searchCriteriaList);

        final Page<? extends Document> page = documentSearchService.search(
            searchRequest,
            BlueprintType.CASE,
            PageRequest.of(0, 10, Sort.by(Direction.DESC, "$.street"))
        );
        assertThat(page).isNotNull();
        assertThat(page.getTotalElements()).isEqualTo(4);
        assertThat(page.getContent().get(0).content().asJson().findPath("street").asText()).isEqualTo("Kalverstraat");
        assertThat(page.getContent().get(1).content().asJson().findPath("street").asText()).isEqualTo("Kalverstraat");
        assertThat(page.getContent().get(2).content().asJson().findPath("street").asText()).isEqualTo("Funenpark");
        assertThat(page.getContent().get(3).content().asJson().findPath("street").asText()).isEqualTo("Alexanderkade");
    }

    @Test
    @WithMockUser(username = USERNAME, authorities = FULL_ACCESS_ROLE)
    void searchShouldOrderAllDocumentsByMultipleProperties() {

        createDocument("{\"street\": \"Alexanderkade\", \"number\": 7}");
        createDocument("{\"street\": \"Westerkade\", \"number\": 1}");
        createDocument("{\"street\": \"Alexanderkade\", \"number\": 3}");
        createDocument("{\"street\": \"Westerkade\", \"number\": 4}");

        final List<SearchCriteria> searchCriteriaList = List.of(
            new SearchCriteria("$.street", "kade")
        );

        SearchRequest searchRequest = new SearchRequest();
        searchRequest.setDocumentDefinitionName(definition.id().name());
        searchRequest.setOtherFilters(searchCriteriaList);

        final Page<? extends Document> page = documentSearchService.search(
            searchRequest,
            BlueprintType.CASE,
            PageRequest.of(0, 10, Sort.by("$.street", "$.number"))
        );
        assertThat(page).isNotNull();
        assertThat(page.getTotalElements()).isEqualTo(4);
        assertThat(page.getContent().get(0).content().asJson().findPath("street").asText()).isEqualTo("Alexanderkade");
        assertThat(page.getContent().get(0).content().asJson().findPath("number").asInt()).isEqualTo(3);
        assertThat(page.getContent().get(1).content().asJson().findPath("street").asText()).isEqualTo("Alexanderkade");
        assertThat(page.getContent().get(1).content().asJson().findPath("number").asInt()).isEqualTo(7);
        assertThat(page.getContent().get(2).content().asJson().findPath("street").asText()).isEqualTo("Westerkade");
        assertThat(page.getContent().get(2).content().asJson().findPath("number").asInt()).isEqualTo(1);
        assertThat(page.getContent().get(3).content().asJson().findPath("street").asText()).isEqualTo("Westerkade");
        assertThat(page.getContent().get(3).content().asJson().findPath("number").asInt()).isEqualTo(4);
    }

    @Test
    @WithMockUser(username = USERNAME, authorities = FULL_ACCESS_ROLE)
    void searchShouldOrderAllDocumentsByOtherField() {

        CreateDocumentResult documentOne = createDocument("{\"street\": \"Alexanderkade\"}");
        CreateDocumentResult documentTwo = createDocument("{\"street\": \"Alexanderkade\"}");

        final List<SearchCriteria> searchCriteriaList = List.of(
            new SearchCriteria("$.street", "kade")
        );

        SearchRequest searchRequest = new SearchRequest();
        searchRequest.setDocumentDefinitionName(definition.id().name());
        searchRequest.setOtherFilters(searchCriteriaList);

        final Page<? extends Document> page = documentSearchService.search(
            searchRequest,
            BlueprintType.CASE,
            PageRequest.of(0, 10, Sort.by(Direction.DESC, "sequence"))
        );
        assertThat(page).isNotNull();
        assertThat(page.getTotalElements()).isEqualTo(2);
        assertThat(page.getContent().get(0).sequence()).isEqualTo(documentTwo.resultingDocument()
            .orElseThrow()
            .sequence());
        assertThat(page.getContent().get(1).sequence()).isEqualTo(documentOne.resultingDocument()
            .orElseThrow()
            .sequence());
    }

    @Test
    @WithMockUser(username = USERNAME, authorities = FULL_ACCESS_ROLE)
    void searchShouldOrderAllDocumentsWithoutCapitals() {

        CreateDocumentResult documentOne = createDocument("{\"street\": \"abc\",\"place\": \"test\"}");
        CreateDocumentResult documentTwo = createDocument("{\"street\": \"Ade\",\"place\": \"test\"}");

        final List<SearchCriteria> searchCriteriaList = List.of(
            new SearchCriteria("$.place", "test")
        );

        SearchRequest searchRequest = new SearchRequest();
        searchRequest.setDocumentDefinitionName(definition.id().name());
        searchRequest.setOtherFilters(searchCriteriaList);

        final Page<? extends Document> page = documentSearchService.search(
            searchRequest,
            BlueprintType.CASE,
            PageRequest.of(0, 10, Sort.by(Direction.ASC, "$.street"))
        );
        assertThat(page).isNotNull();
        assertThat(page.getTotalElements()).isEqualTo(2);
        assertThat(page.getContent().get(0).id()).isEqualTo(documentOne.resultingDocument().orElseThrow().id());
        assertThat(page.getContent().get(1).id()).isEqualTo(documentTwo.resultingDocument().orElseThrow().id());
    }

    @Test
    @WithMockUser(username = USERNAME, authorities = FULL_ACCESS_ROLE)
    void searchShouldOrderAllDocumentsBasedOnAssigneeFullName() {
        documentRepository.deleteAllInBatch();
        var documentOne = (JsonSchemaDocument) createDocument("{}").resultingDocument().orElseThrow();
        var documentTwo = (JsonSchemaDocument) createDocument("{}").resultingDocument().orElseThrow();
        var documentThree = (JsonSchemaDocument) createDocument("{}").resultingDocument().orElseThrow();
        documentOne.setAssignee("1111", "Beth Xander");
        documentTwo.setAssignee("2222", "Anna Yablon");
        documentThree.setAssignee("33", "Beth Zabala");
        documentRepository.saveAll(List.of(documentOne, documentTwo, documentThree));

        final Page<? extends Document> page = documentSearchService.search(
            new SearchRequest(),
            BlueprintType.CASE,
            PageRequest.of(0, 10, Sort.by(Direction.DESC, "assigneeFullName"))
        );

        assertThat(page).isNotNull();
        assertThat(page.getTotalElements()).isEqualTo(3);
        var content = page.getContent();
        assertThat(content.get(0).assigneeFullName()).isEqualTo("Beth Zabala");
        assertThat(content.get(1).assigneeFullName()).isEqualTo("Beth Xander");
        assertThat(content.get(2).assigneeFullName()).isEqualTo("Anna Yablon");
    }

    @Test
    @WithMockUser(username = USERNAME, authorities = FULL_ACCESS_ROLE)
    void searchShouldReturnDisjunctPagesWhenAllDocumentsShareTheSameAssigneeFullName() {
        documentRepository.deleteAllInBatch();
        var documents = Stream.generate(() -> (JsonSchemaDocument) createDocument("{}").resultingDocument().orElseThrow())
            .limit(25)
            .collect(Collectors.toList());
        documents.forEach(document -> document.setAssignee("1111", "Beth Xander"));
        documentRepository.saveAll(documents);

        var sort = Sort.by(Direction.DESC, "assigneeFullName");
        var firstPageIds = searchDocumentIds(PageRequest.of(0, 10, sort));
        var secondPageIds = searchDocumentIds(PageRequest.of(1, 10, sort));
        var thirdPageIds = searchDocumentIds(PageRequest.of(2, 10, sort));
        var allTwentyFiveIds = searchDocumentIds(PageRequest.of(0, 25, sort));

        assertThat(firstPageIds).hasSize(10);
        assertThat(secondPageIds).hasSize(10);
        assertThat(thirdPageIds).hasSize(5);
        assertThat(firstPageIds).doesNotContainAnyElementsOf(secondPageIds);
        var pagedIds = Stream.of(firstPageIds, secondPageIds, thirdPageIds)
            .flatMap(List::stream)
            .collect(Collectors.toList());
        assertThat(pagedIds).hasSize(25);
        assertThat(pagedIds).doesNotHaveDuplicates();
        assertThat(pagedIds).isSorted();
        assertThat(pagedIds).isEqualTo(allTwentyFiveIds);
    }

    @Test
    @WithMockUser(username = USERNAME, authorities = FULL_ACCESS_ROLE)
    void shouldSearchWithSearchRequestAndLikeText() {
        documentRepository.deleteAllInBatch();

        createDocument("{\"street\": \"Alexanderkade\"}").resultingDocument().orElseThrow();
        createDocument("{\"street\": \"Alexanderkade\"}").resultingDocument().orElseThrow();

        var searchRequest = new AdvancedSearchRequest()
            .addOtherFilters(new AdvancedSearchRequest.OtherFilter()
                .addValue("kade")
                .searchType(LIKE)
                .path("doc:street"));

        var result = documentSearchService.search(
            definition.id().name(),
            BlueprintType.CASE,
            searchRequest,
            PageRequest.of(0, 10, Sort.by(Direction.DESC, "doc:street"))
        );

        assertThat(result).isNotNull();
        assertThat(result.getTotalElements()).isEqualTo(2);
    }

    @Test
    @WithMockUser(username = USERNAME, authorities = FULL_ACCESS_ROLE)
    void shouldSearchWithSearchRequestAndLikeTextInListOfMultipleValues() {
        documentRepository.deleteAllInBatch();

        createDocument("{\"street\": \"Funenpark\"}").resultingDocument().orElseThrow();
        createDocument("{\"street\": \"Alexanderkade\"}").resultingDocument().orElseThrow();
        createDocument("{\"street\": \"Czaar Peterstraat\"}").resultingDocument().orElseThrow();

        var searchRequest = new AdvancedSearchRequest()
            .addOtherFilters(new AdvancedSearchRequest.OtherFilter()
                .addValue("kade")
                .addValue("park")
                .searchType(LIKE)
                .path("doc:street"));

        var result = documentSearchService.search(
            definition.id().name(),
            BlueprintType.CASE,
            searchRequest,
            PageRequest.of(0, 10, Sort.by(Direction.DESC, "doc:street"))
        );

        assertThat(result).isNotNull();
        assertThat(result.getTotalElements()).isEqualTo(2);
    }

    @Test
    @WithMockUser(username = USERNAME, authorities = FULL_ACCESS_ROLE)
    void shouldSearchWithSearchRequestAndTextInListOfMultipleValues() {
        documentRepository.deleteAllInBatch();

        createDocument("{\"street\": \"Funenpark\"}").resultingDocument().orElseThrow();
        createDocument("{\"street\": \"Alexanderkade\"}").resultingDocument().orElseThrow();
        createDocument("{\"street\": \"Czaar Peterstraat\"}").resultingDocument().orElseThrow();

        var searchRequest = new AdvancedSearchRequest()
            .addOtherFilters(new AdvancedSearchRequest.OtherFilter()
                .addValue("Funenpark")
                .addValue("Alexanderkade")
                .addValue("straat") // should not find this one since it's EQUAL not LIKE
                .searchType(EQUAL)
                .path("doc:street"));

        var result = documentSearchService.search(
            definition.id().name(),
            BlueprintType.CASE,
            searchRequest,
            PageRequest.of(0, 10, Sort.by(Direction.DESC, "doc:street"))
        );

        assertThat(result).isNotNull();
        assertThat(result.getTotalElements()).isEqualTo(2);
    }


    @Test
    @WithMockUser(username = USERNAME, authorities = FULL_ACCESS_ROLE)
    void shouldSearchWithSearchRequestAndBetweenRangedValues() {
        documentRepository.deleteAllInBatch();

        createDocument("{\"housenumber\": 1}").resultingDocument().orElseThrow();
        createDocument("{\"housenumber\": 2}").resultingDocument().orElseThrow();
        createDocument("{\"housenumber\": 3}").resultingDocument().orElseThrow();

        var searchRequest = new AdvancedSearchRequest()
            .addOtherFilters(new AdvancedSearchRequest.OtherFilter()
                .rangeFrom(1)
                .rangeTo(2)
                .searchType(BETWEEN)
                .path("doc:housenumber"));

        var result = documentSearchService.search(
            definition.id().name(),
            BlueprintType.CASE,
            searchRequest,
            PageRequest.of(0, 10, Sort.by(Direction.ASC, "doc:housenumber"))
        );

        assertThat(result).isNotNull();
        assertThat(result.getTotalElements()).isEqualTo(2);

        var content = result.getContent();
        assertTrue(content.get(0).content().getValueBy(JsonPointer.valueOf("/housenumber")).isPresent());
        assertTrue(content.get(1).content().getValueBy(JsonPointer.valueOf("/housenumber")).isPresent());
        assertEquals(1, content.get(0).content().getValueBy(JsonPointer.valueOf("/housenumber")).get().asInt());
        assertEquals(2, content.get(1).content().getValueBy(JsonPointer.valueOf("/housenumber")).get().asInt());
    }

    @Test
    @WithMockUser(username = USERNAME, authorities = FULL_ACCESS_ROLE)
    void shouldSearchWithSearchRequestAndFromRangedValue() {
        documentRepository.deleteAllInBatch();

        createDocument("{\"housenumber\": 1}").resultingDocument().orElseThrow();
        createDocument("{\"housenumber\": 2}").resultingDocument().orElseThrow();
        createDocument("{\"housenumber\": 3}").resultingDocument().orElseThrow();

        var searchRequest = new AdvancedSearchRequest()
            .addOtherFilters(new AdvancedSearchRequest.OtherFilter()
                .rangeFrom(2)
                .searchType(GREATER_THAN_OR_EQUAL_TO)
                .path("doc:housenumber"));

        var result = documentSearchService.search(
            definition.id().name(),
            BlueprintType.CASE,
            searchRequest,
            PageRequest.of(0, 10, Sort.by(Direction.ASC, "doc:housenumber"))
        );

        assertThat(result).isNotNull();
        assertThat(result.getTotalElements()).isEqualTo(2);

        var content = result.getContent();
        assertTrue(content.get(0).content().getValueBy(JsonPointer.valueOf("/housenumber")).isPresent());
        assertTrue(content.get(1).content().getValueBy(JsonPointer.valueOf("/housenumber")).isPresent());
        assertEquals(2, content.get(0).content().getValueBy(JsonPointer.valueOf("/housenumber")).get().asInt());
        assertEquals(3, content.get(1).content().getValueBy(JsonPointer.valueOf("/housenumber")).get().asInt());
    }

    @Test
    @WithMockUser(username = USERNAME, authorities = FULL_ACCESS_ROLE)
    void shouldSearchWithSearchRequestAndToRangedValue() {
        documentRepository.deleteAllInBatch();

        createDocument("{\"housenumber\": 1}").resultingDocument().orElseThrow();
        createDocument("{\"housenumber\": 2}").resultingDocument().orElseThrow();
        createDocument("{\"housenumber\": 3}").resultingDocument().orElseThrow();

        var searchRequest = new AdvancedSearchRequest()
            .addOtherFilters(new AdvancedSearchRequest.OtherFilter()
                .rangeTo(1)
                .searchType(LESS_THAN_OR_EQUAL_TO)
                .path("doc:housenumber"));

        var result = documentSearchService.search(
            definition.id().name(),
            BlueprintType.CASE,
            searchRequest,
            PageRequest.of(0, 10, Sort.by(Direction.ASC, "doc:housenumber"))
        );

        assertThat(result).isNotNull();
        assertThat(result.getTotalElements()).isEqualTo(1);

        var content = result.getContent();
        assertTrue(content.get(0).content().getValueBy(JsonPointer.valueOf("/housenumber")).isPresent());
        assertEquals(1, content.get(0).content().getValueBy(JsonPointer.valueOf("/housenumber")).get().asInt());
    }

    @Test
    @WithMockUser(username = USERNAME, authorities = FULL_ACCESS_ROLE)
    void shouldFailOnFromSearchWithoutRangeFrom() {
        documentRepository.deleteAllInBatch();

        createDocument("{\"housenumber\": 1}").resultingDocument().orElseThrow();
        createDocument("{\"housenumber\": 2}").resultingDocument().orElseThrow();
        createDocument("{\"housenumber\": 3}").resultingDocument().orElseThrow();

        var searchRequest = new AdvancedSearchRequest()
            .addOtherFilters(new AdvancedSearchRequest.OtherFilter()
                .rangeTo(2)
                .searchType(GREATER_THAN_OR_EQUAL_TO)
                .path("doc:housenumber"));

        assertThrows(
            ValidationException.class, () -> documentSearchService.search(
                definition.id().name(),
                BlueprintType.CASE,
                searchRequest,
                PageRequest.of(0, 10)
            )
        );
    }

    @Test
    @WithMockUser(username = USERNAME, authorities = FULL_ACCESS_ROLE)
    void shouldSearchWithSearchRequestAndRangedDateValues() {
        documentRepository.deleteAllInBatch();

        createDocument("{\"movedAtDate\": \"2022-01-01\"}").resultingDocument().orElseThrow();
        createDocument("{\"movedAtDate\": \"2022-02-01\"}").resultingDocument().orElseThrow();
        createDocument("{\"movedAtDate\": \"2022-03-01\"}").resultingDocument().orElseThrow();

        var searchRequest = new AdvancedSearchRequest()
            .addOtherFilters(new AdvancedSearchRequest.OtherFilter()
                .rangeFrom(LocalDate.parse("2022-01-01"))
                .rangeTo(LocalDate.parse("2022-02-01"))
                .searchType(BETWEEN)
                .path("doc:movedAtDate"));

        var result = documentSearchService.search(
            definition.id().name(),
            BlueprintType.CASE,
            searchRequest,
            PageRequest.of(0, 10, Sort.by(Direction.ASC, "doc:movedAtDate"))
        );

        assertThat(result).isNotNull();
        assertThat(result.getTotalElements()).isEqualTo(2);

        var content = result.getContent();
        assertTrue(content.get(0).content().getValueBy(JsonPointer.valueOf("/movedAtDate")).isPresent());
        assertTrue(content.get(1).content().getValueBy(JsonPointer.valueOf("/movedAtDate")).isPresent());
        assertEquals(
            "2022-01-01",
            content.get(0).content().getValueBy(JsonPointer.valueOf("/movedAtDate")).get().asText()
        );
        assertEquals(
            "2022-02-01",
            content.get(1).content().getValueBy(JsonPointer.valueOf("/movedAtDate")).get().asText()
        );
    }

    @Test
    @WithMockUser(username = USERNAME, authorities = FULL_ACCESS_ROLE)
    void shouldSearchWithSearchRequestAndFromDateTimeValues() {
        documentRepository.deleteAllInBatch();

        createDocument("{\"movedAtDateTime\": \"2022-01-01T12:00:00\"}").resultingDocument().orElseThrow();
        createDocument("{\"movedAtDateTime\": \"2022-01-01T12:10:00\"}").resultingDocument().orElseThrow();
        createDocument("{\"movedAtDateTime\": \"2022-01-01T12:20:00\"}").resultingDocument().orElseThrow();

        var searchRequest = new AdvancedSearchRequest()
            .addOtherFilters(new AdvancedSearchRequest.OtherFilter()
                .rangeFrom(LocalDateTime.parse("2022-01-01T12:10:00"))
                .searchType(GREATER_THAN_OR_EQUAL_TO)
                .path("doc:movedAtDateTime"));

        var result = documentSearchService.search(
            definition.id().name(),
            BlueprintType.CASE,
            searchRequest,
            PageRequest.of(0, 10, Sort.by(Direction.ASC, "doc:movedAtDateTime"))
        );

        assertThat(result).isNotNull();
        assertThat(result.getTotalElements()).isEqualTo(2);

        var content = result.getContent();
        assertTrue(content.get(0).content().getValueBy(JsonPointer.valueOf("/movedAtDateTime")).isPresent());
        assertTrue(content.get(1).content().getValueBy(JsonPointer.valueOf("/movedAtDateTime")).isPresent());
        assertEquals(
            "2022-01-01T12:10:00",
            content.get(0).content().getValueBy(JsonPointer.valueOf("/movedAtDateTime")).get().asText()
        );
        assertEquals(
            "2022-01-01T12:20:00",
            content.get(1).content().getValueBy(JsonPointer.valueOf("/movedAtDateTime")).get().asText()
        );
    }

    @Test
    @WithMockUser(username = USERNAME, authorities = FULL_ACCESS_ROLE)
    void shouldSortByDateFieldChronologicallyAsc() {
        documentRepository.deleteAllInBatch();
        searchFieldRepository.deleteAllByIdCaseDefinitionKey(definition.id().name());

        var searchField = new SearchField(
            "buildDate", "doc:buildDate", SearchFieldDataType.DATE,
            SearchFieldFieldType.SINGLE, SearchFieldMatchType.EXACT, null, 0, null
        );
        var searchFieldId = SearchFieldId.newId(definition.id().name()).newIdentity();
        searchField.setId(searchFieldId);
        searchFieldRepository.save(searchField);

        createDocument("{\"buildDate\": \"2024-12-01\"}").resultingDocument().orElseThrow();
        createDocument("{\"buildDate\": \"2023-06-15\"}").resultingDocument().orElseThrow();
        createDocument("{\"buildDate\": \"2024-01-20\"}").resultingDocument().orElseThrow();

        var result = documentSearchService.search(
            definition.id().name(),
            BlueprintType.CASE,
            new AdvancedSearchRequest(),
            PageRequest.of(0, 10, Sort.by(Direction.ASC, "doc:buildDate"))
        );

        assertThat(result.getTotalElements()).isEqualTo(3);
        var content = result.getContent();
        assertEquals("2023-06-15", content.get(0).content().getValueBy(JsonPointer.valueOf("/buildDate")).get().asText());
        assertEquals("2024-01-20", content.get(1).content().getValueBy(JsonPointer.valueOf("/buildDate")).get().asText());
        assertEquals("2024-12-01", content.get(2).content().getValueBy(JsonPointer.valueOf("/buildDate")).get().asText());
    }

    @Test
    @WithMockUser(username = USERNAME, authorities = FULL_ACCESS_ROLE)
    void shouldSortByDateFieldChronologicallyDesc() {
        documentRepository.deleteAllInBatch();
        searchFieldRepository.deleteAllByIdCaseDefinitionKey(definition.id().name());

        var searchField = new SearchField(
            "buildDate", "doc:buildDate", SearchFieldDataType.DATE,
            SearchFieldFieldType.SINGLE, SearchFieldMatchType.EXACT, null, 0, null
        );
        var searchFieldId = SearchFieldId.newId(definition.id().name()).newIdentity();
        searchField.setId(searchFieldId);
        searchFieldRepository.save(searchField);

        createDocument("{\"buildDate\": \"2024-12-01\"}").resultingDocument().orElseThrow();
        createDocument("{\"buildDate\": \"2023-06-15\"}").resultingDocument().orElseThrow();
        createDocument("{\"buildDate\": \"2024-01-20\"}").resultingDocument().orElseThrow();

        var result = documentSearchService.search(
            definition.id().name(),
            BlueprintType.CASE,
            new AdvancedSearchRequest(),
            PageRequest.of(0, 10, Sort.by(Direction.DESC, "doc:buildDate"))
        );

        assertThat(result.getTotalElements()).isEqualTo(3);
        var content = result.getContent();
        assertEquals("2024-12-01", content.get(0).content().getValueBy(JsonPointer.valueOf("/buildDate")).get().asText());
        assertEquals("2024-01-20", content.get(1).content().getValueBy(JsonPointer.valueOf("/buildDate")).get().asText());
        assertEquals("2023-06-15", content.get(2).content().getValueBy(JsonPointer.valueOf("/buildDate")).get().asText());
    }

    @Test
    @WithMockUser(username = USERNAME, authorities = FULL_ACCESS_ROLE)
    void shouldSortByDateTimeFieldChronologicallyAsc() {
        documentRepository.deleteAllInBatch();
        searchFieldRepository.deleteAllByIdCaseDefinitionKey(definition.id().name());

        var searchField = new SearchField(
            "buildDate", "doc:buildDate", SearchFieldDataType.DATETIME,
            SearchFieldFieldType.SINGLE, SearchFieldMatchType.EXACT, null, 0, null
        );
        var searchFieldId = SearchFieldId.newId(definition.id().name()).newIdentity();
        searchField.setId(searchFieldId);
        searchFieldRepository.save(searchField);

        createDocument("{\"buildDate\": \"2024-01-01T23:00:00\"}").resultingDocument().orElseThrow();
        createDocument("{\"buildDate\": \"2024-01-01T08:30:00\"}").resultingDocument().orElseThrow();
        createDocument("{\"buildDate\": \"2024-01-01T15:45:00\"}").resultingDocument().orElseThrow();

        var result = documentSearchService.search(
            definition.id().name(),
            BlueprintType.CASE,
            new AdvancedSearchRequest(),
            PageRequest.of(0, 10, Sort.by(Direction.ASC, "doc:buildDate"))
        );

        assertThat(result.getTotalElements()).isEqualTo(3);
        var content = result.getContent();
        assertEquals("2024-01-01T08:30:00", content.get(0).content().getValueBy(JsonPointer.valueOf("/buildDate")).get().asText());
        assertEquals("2024-01-01T15:45:00", content.get(1).content().getValueBy(JsonPointer.valueOf("/buildDate")).get().asText());
        assertEquals("2024-01-01T23:00:00", content.get(2).content().getValueBy(JsonPointer.valueOf("/buildDate")).get().asText());
    }

    @Test
    @WithMockUser(username = USERNAME, authorities = FULL_ACCESS_ROLE)
    void shouldSortByDateFieldIncludingTimeWithinSameDay() {
        documentRepository.deleteAllInBatch();
        searchFieldRepository.deleteAllByIdCaseDefinitionKey(definition.id().name());

        var searchField = new SearchField(
            "buildDate", "doc:buildDate", SearchFieldDataType.DATE,
            SearchFieldFieldType.SINGLE, SearchFieldMatchType.EXACT, null, 0, null
        );
        searchField.setId(SearchFieldId.newId(definition.id().name()).newIdentity());
        searchFieldRepository.save(searchField);

        createDocument("{\"buildDate\": \"2024-01-01T23:00:00\"}").resultingDocument().orElseThrow();
        createDocument("{\"buildDate\": \"2024-01-01T08:30:00\"}").resultingDocument().orElseThrow();
        createDocument("{\"buildDate\": \"2024-01-01T15:45:00\"}").resultingDocument().orElseThrow();

        var result = documentSearchService.search(
            definition.id().name(),
            BlueprintType.CASE,
            new AdvancedSearchRequest(),
            PageRequest.of(0, 10, Sort.by(Direction.ASC, "doc:buildDate"))
        );

        assertThat(result.getContent())
            .extracting(doc -> doc.content().getValueBy(JsonPointer.valueOf("/buildDate")).get().asText())
            .containsExactly("2024-01-01T08:30:00", "2024-01-01T15:45:00", "2024-01-01T23:00:00");
    }

    @Test
    @WithMockUser(username = USERNAME, authorities = FULL_ACCESS_ROLE)
    void shouldSortByDateTimeFieldChronologicallyDesc() {
        documentRepository.deleteAllInBatch();
        searchFieldRepository.deleteAllByIdCaseDefinitionKey(definition.id().name());

        var searchField = new SearchField(
            "buildDate", "doc:buildDate", SearchFieldDataType.DATETIME,
            SearchFieldFieldType.SINGLE, SearchFieldMatchType.EXACT, null, 0, null
        );
        var searchFieldId = SearchFieldId.newId(definition.id().name()).newIdentity();
        searchField.setId(searchFieldId);
        searchFieldRepository.save(searchField);

        createDocument("{\"buildDate\": \"2024-01-01T23:00:00\"}").resultingDocument().orElseThrow();
        createDocument("{\"buildDate\": \"2024-01-01T08:30:00\"}").resultingDocument().orElseThrow();
        createDocument("{\"buildDate\": \"2024-01-01T15:45:00\"}").resultingDocument().orElseThrow();

        var result = documentSearchService.search(
            definition.id().name(),
            BlueprintType.CASE,
            new AdvancedSearchRequest(),
            PageRequest.of(0, 10, Sort.by(Direction.DESC, "doc:buildDate"))
        );

        assertThat(result.getTotalElements()).isEqualTo(3);
        var content = result.getContent();
        assertEquals("2024-01-01T23:00:00", content.get(0).content().getValueBy(JsonPointer.valueOf("/buildDate")).get().asText());
        assertEquals("2024-01-01T15:45:00", content.get(1).content().getValueBy(JsonPointer.valueOf("/buildDate")).get().asText());
        assertEquals("2024-01-01T08:30:00", content.get(2).content().getValueBy(JsonPointer.valueOf("/buildDate")).get().asText());
    }

    @Test
    @WithMockUser(username = USERNAME, authorities = FULL_ACCESS_ROLE)
    void shouldSortByNumberFieldNumericallyAsc() {
        documentRepository.deleteAllInBatch();
        searchFieldRepository.deleteAllByIdCaseDefinitionKey(definition.id().name());

        var searchField = new SearchField(
            "housenumber", "doc:housenumber", SearchFieldDataType.NUMBER,
            SearchFieldFieldType.SINGLE, SearchFieldMatchType.EXACT, null, 0, null
        );
        var searchFieldId = SearchFieldId.newId(definition.id().name()).newIdentity();
        searchField.setId(searchFieldId);
        searchFieldRepository.save(searchField);

        createDocument("{\"housenumber\": 3}").resultingDocument().orElseThrow();
        createDocument("{\"housenumber\": 20}").resultingDocument().orElseThrow();
        createDocument("{\"housenumber\": 10}").resultingDocument().orElseThrow();

        var result = documentSearchService.search(
            definition.id().name(),
            BlueprintType.CASE,
            new AdvancedSearchRequest(),
            PageRequest.of(0, 10, Sort.by(Direction.ASC, "doc:housenumber"))
        );

        assertThat(result.getTotalElements()).isEqualTo(3);
        var content = result.getContent();
        // Without numeric sorting, string order would be "10", "20", "3"
        assertEquals(3, content.get(0).content().getValueBy(JsonPointer.valueOf("/housenumber")).get().asInt());
        assertEquals(10, content.get(1).content().getValueBy(JsonPointer.valueOf("/housenumber")).get().asInt());
        assertEquals(20, content.get(2).content().getValueBy(JsonPointer.valueOf("/housenumber")).get().asInt());
    }

    @Test
    @WithMockUser(username = USERNAME, authorities = FULL_ACCESS_ROLE)
    void shouldSortByNumberFieldNumericallyDesc() {
        documentRepository.deleteAllInBatch();
        searchFieldRepository.deleteAllByIdCaseDefinitionKey(definition.id().name());

        var searchField = new SearchField(
            "housenumber", "doc:housenumber", SearchFieldDataType.NUMBER,
            SearchFieldFieldType.SINGLE, SearchFieldMatchType.EXACT, null, 0, null
        );
        var searchFieldId = SearchFieldId.newId(definition.id().name()).newIdentity();
        searchField.setId(searchFieldId);
        searchFieldRepository.save(searchField);

        createDocument("{\"housenumber\": 3}").resultingDocument().orElseThrow();
        createDocument("{\"housenumber\": 20}").resultingDocument().orElseThrow();
        createDocument("{\"housenumber\": 10}").resultingDocument().orElseThrow();

        var result = documentSearchService.search(
            definition.id().name(),
            BlueprintType.CASE,
            new AdvancedSearchRequest(),
            PageRequest.of(0, 10, Sort.by(Direction.DESC, "doc:housenumber"))
        );

        assertThat(result.getTotalElements()).isEqualTo(3);
        var content = result.getContent();
        // Without numeric sorting, string order would be "3", "20", "10"
        assertEquals(20, content.get(0).content().getValueBy(JsonPointer.valueOf("/housenumber")).get().asInt());
        assertEquals(10, content.get(1).content().getValueBy(JsonPointer.valueOf("/housenumber")).get().asInt());
        assertEquals(3, content.get(2).content().getValueBy(JsonPointer.valueOf("/housenumber")).get().asInt());
    }

    @Test
    @WithMockUser(username = "example@ritense.com", authorities = FULL_ACCESS_ROLE)
    void shouldSearchWithSearchRequestAndCreatedBy() {
        documentRepository.deleteAllInBatch();

        createDocument("{}");

        var searchRequest = new AdvancedSearchRequest()
            .addOtherFilters(new AdvancedSearchRequest.OtherFilter()
                .addValue("example@ritense.com")
                .searchType(EQUAL)
                .path("case:createdBy"));

        var result = documentSearchService.search(
            definition.id().name(),
            BlueprintType.CASE,
            searchRequest,
            Pageable.unpaged()
        );

        assertThat(result).isNotNull();
        assertThat(result.getTotalElements()).isEqualTo(1);

        var content = result.getContent();
        assertEquals("example@ritense.com", content.get(0).createdBy());
    }

    @Test
    @WithMockUser(username = USERNAME, authorities = FULL_ACCESS_ROLE)
    void shouldSearchWithSearchRequestAndOrderBySequence() {
        documentRepository.deleteAllInBatch();

        var document1 = createDocument("{}").resultingDocument().orElseThrow();
        var document2 = createDocument("{}").resultingDocument().orElseThrow();
        var document3 = createDocument("{}").resultingDocument().orElseThrow();

        var result = documentSearchService.search(
            definition.id().name(),
            BlueprintType.CASE,
            new AdvancedSearchRequest(),
            PageRequest.of(0, 10, Sort.by(Direction.DESC, "case:sequence"))
        );

        assertThat(result).isNotNull();
        assertThat(result.getTotalElements()).isEqualTo(3);

        var content = result.getContent();
        assertEquals(document3.sequence(), content.get(0).sequence());
        assertEquals(document2.sequence(), content.get(1).sequence());
        assertEquals(document1.sequence(), content.get(2).sequence());
    }

    @Test
    @WithMockUser(username = USERNAME, authorities = FULL_ACCESS_ROLE)
    void shouldSearchForCreatedOnCasePropertyWithLocalDateClass() {
        documentRepository.deleteAllInBatch();

        var document = createDocument("{}").resultingDocument().orElseThrow();

        var searchRequest = new AdvancedSearchRequest()
            .addOtherFilters(new AdvancedSearchRequest.OtherFilter()
                .addValue(document.createdOn().toLocalDate())
                .searchType(EQUAL)
                .path("case:createdOn"));

        var result = documentSearchService.search(
            definition.id().name(),
            BlueprintType.CASE,
            searchRequest,
            Pageable.unpaged()
        );

        assertThat(result).isNotNull();
        assertThat(result.getTotalElements()).isEqualTo(1);
    }

    @Test
    @WithMockUser(username = USERNAME, authorities = FULL_ACCESS_ROLE)
    void shouldSearchForBooleanTrueProperty() {
        documentRepository.deleteAllInBatch();

        createDocument("{\"loan-approved\": true}").resultingDocument().orElseThrow();
        createDocument("{\"loan-approved\": false}").resultingDocument().orElseThrow();

        var searchRequest = new AdvancedSearchRequest()
            .addOtherFilters(new AdvancedSearchRequest.OtherFilter()
                .addValue(true)
                .searchType(EQUAL)
                .path("doc:\"loan-approved\""));

        var result = documentSearchService.search(
            definition.id().name(),
            BlueprintType.CASE,
            searchRequest,
            Pageable.unpaged()
        );

        assertThat(result).isNotNull();
        assertThat(result.getTotalElements()).isEqualTo(1);
        assertThat(result.toList()
            .get(0)
            .content()
            .getValueBy(JsonPointer.valueOf("/loan-approved"))
            .get()
            .booleanValue())
            .isTrue();
    }

    @Test
    @WithMockUser(username = USERNAME, authorities = FULL_ACCESS_ROLE)
    void shouldSearchForBooleanFalseProperty() {
        documentRepository.deleteAllInBatch();

        createDocument("{\"loan-approved\": true}").resultingDocument().orElseThrow();
        createDocument("{\"loan-approved\": false}").resultingDocument().orElseThrow();

        var searchRequest = new AdvancedSearchRequest()
            .addOtherFilters(new AdvancedSearchRequest.OtherFilter()
                .addValue(false)
                .searchType(EQUAL)
                .path("doc:\"loan-approved\""));

        var result = documentSearchService.search(
            definition.id().name(),
            BlueprintType.CASE,
            searchRequest,
            Pageable.unpaged()
        );

        assertThat(result).isNotNull();
        assertThat(result.getTotalElements()).isEqualTo(1);
        assertThat(result.toList()
            .get(0)
            .content()
            .getValueBy(JsonPointer.valueOf("/loan-approved"))
            .orElseThrow()
            .booleanValue())
            .isFalse();
    }

    @Test
    @WithMockUser(username = USERNAME, authorities = FULL_ACCESS_ROLE)
    void shouldSearchForIntegerProperty() {
        documentRepository.deleteAllInBatch();

        createDocument("{\"size\": 5}").resultingDocument().orElseThrow();
        createDocument("{\"size\": 6}").resultingDocument().orElseThrow();

        var searchRequest = new AdvancedSearchRequest()
            .addOtherFilters(new AdvancedSearchRequest.OtherFilter()
                .addValue(5)
                .searchType(EQUAL)
                .path("doc:size"));

        var result = documentSearchService.search(
            definition.id().name(),
            BlueprintType.CASE,
            searchRequest,
            Pageable.unpaged()
        );

        assertThat(result).isNotNull();
        assertThat(result.getTotalElements()).isEqualTo(1);
    }

    @Test
    @WithMockUser(username = USERNAME, authorities = FULL_ACCESS_ROLE)
    void shouldSearchWithSearchRequestWithMultipleFieldsUsingAnd() {
        documentRepository.deleteAllInBatch();

        createDocument("{\"street\": \"Funenpark\", \"registrationDate\": \"1999-10-23\"}").resultingDocument()
            .orElseThrow();
        createDocument("{\"street\": \"Funenpark\", \"registrationDate\": \"2017-06-01\"}").resultingDocument()
            .orElseThrow();
        createDocument("{\"street\": \"Czaar Peterstraat\", \"registrationDate\": \"2017-06-01\"}").resultingDocument()
            .orElseThrow();

        // relying on default SearchOperator being AND
        var searchRequest = new AdvancedSearchRequest()
            .addOtherFilters(new AdvancedSearchRequest.OtherFilter()
                .addValue("Funenpark")
                .searchType(EQUAL)
                .path("doc:street"))
            .addOtherFilters(new AdvancedSearchRequest.OtherFilter()
                .addValue(LocalDate.of(2017, 6, 1))
                .searchType(EQUAL)
                .path("doc:registrationDate"));

        var result = documentSearchService.search(
            definition.id().name(),
            BlueprintType.CASE,
            searchRequest,
            PageRequest.of(0, 10, Sort.by(Direction.DESC, "doc:street"))
        );

        assertThat(result).isNotNull();
        assertThat(result.getTotalElements()).isEqualTo(1);
    }

    @Test
    @WithMockUser(username = USERNAME, authorities = FULL_ACCESS_ROLE)
    void shouldSearchWithSearchRequestWithMultipleFieldsUsingOr() {
        documentRepository.deleteAllInBatch();

        createDocument("{\"street\": \"Funenpark\", \"registrationDate\": \"1999-10-23\"}").resultingDocument()
            .orElseThrow();
        createDocument("{\"street\": \"Funenpark\", \"registrationDate\": \"2017-06-01\"}").resultingDocument()
            .orElseThrow();
        createDocument("{\"street\": \"Czaar Peterstraat\", \"registrationDate\": \"2017-06-01\"}").resultingDocument()
            .orElseThrow();

        var searchRequest = new AdvancedSearchRequest()
            .searchOperator(SearchOperator.OR)
            .addOtherFilters(new AdvancedSearchRequest.OtherFilter()
                .addValue("Funenpark")
                .searchType(EQUAL)
                .path("doc:street"))
            .addOtherFilters(new AdvancedSearchRequest.OtherFilter()
                .addValue(LocalDate.of(2017, 6, 1))
                .searchType(EQUAL)
                .path("doc:registrationDate"));

        var result = documentSearchService.search(
            definition.id().name(),
            BlueprintType.CASE,
            searchRequest,
            PageRequest.of(0, 10, Sort.by(Direction.DESC, "doc:street"))
        );

        assertThat(result).isNotNull();
        assertThat(result.getTotalElements()).isEqualTo(3);
    }

    @Test
    @WithMockUser(username = USERNAME, authorities = FULL_ACCESS_ROLE)
    void shouldNotThrowErrorWhenDateIsNull() {
        documentRepository.deleteAllInBatch();

        createDocument("{\"street\": \"Funenpark\", \"registrationDate\": \"1999-10-23\"}").resultingDocument()
            .orElseThrow();
        createDocument("{\"street\": \"Funenpark\", \"registrationDate\": null}").resultingDocument()
            .orElseThrow();
        createDocument("{\"street\": \"Funenpark\"}, \"registrationDate\": \"\"").resultingDocument()
            .orElseThrow();
        createDocument("{\"street\": \"Funenpark\"}").resultingDocument()
            .orElseThrow();

        var searchRequest = new AdvancedSearchRequest()
            .addOtherFilters(new AdvancedSearchRequest.OtherFilter()
                .addValue(LocalDate.of(1999, 10, 23))
                .searchType(EQUAL)
                .path("doc:registrationDate"));

        var result = documentSearchService.search(
            definition.id().name(),
            BlueprintType.CASE,
            searchRequest,
            PageRequest.of(0, 10, Sort.by(Direction.DESC, "doc:street"))
        );

        assertThat(result).isNotNull();
        assertThat(result.getTotalElements()).isEqualTo(1);
    }

    @Test
    @WithMockUser(username = USERNAME, authorities = FULL_ACCESS_ROLE)
    void shouldSearchWithSearchRequestWithIn() {
        documentRepository.deleteAllInBatch();

        createDocument("{\"street\": \"Funenpark\"}").resultingDocument().orElseThrow();
        createDocument("{\"street\": \"Wallstreet\"}").resultingDocument().orElseThrow();
        createDocument("{\"street\": \"Czaar Peterstraat\"}").resultingDocument().orElseThrow();

        var searchRequest = new AdvancedSearchRequest()
            .addOtherFilters(new AdvancedSearchRequest.OtherFilter()
                .addValue("Funenpark")
                .addValue("Czaar Peterstraat")
                .searchType(IN)
                .path("doc:street"));

        var result = documentSearchService.search(
            definition.id().name(),
            BlueprintType.CASE,
            searchRequest,
            Pageable.unpaged()
        );

        assertThat(result).isNotNull();
        assertThat(result.getTotalElements()).isEqualTo(2);
    }

    @Test
    @WithMockUser(username = USERNAME, authorities = FULL_ACCESS_ROLE)
    void shouldSearchForTeamCases() {
        documentRepository.deleteAllInBatch();

        var document1 = createDocument("{\"street\": \"Alpaccalaan\"}").resultingDocument().orElseThrow();
        var document2 = createDocument("{\"street\": \"Baarnseweg\"}").resultingDocument().orElseThrow();
        var document3 = createDocument("{\"street\": \"Comeniuslaan\"}").resultingDocument().orElseThrow();

        when(teamManagementService.findTeamKeysByUsername(USERNAME)).thenReturn(List.of("team1"));
        mockTeamFindByKey("team1", "Team 1");
        mockTeamFindByKey("team2", "Team 2");

        runWithoutAuthorization(() -> {
            documentService.assignTeamToDocument(document1.id().getId(), "team1");
            documentService.assignTeamToDocument(document2.id().getId(), "team2");
            return null;
        });

        var searchRequest = new AdvancedSearchRequest()
            .assigneeFilter(AssigneeFilter.TEAM);

        var result = documentSearchService.search(
            definition.id().name(),
            BlueprintType.CASE,
            searchRequest,
            PageRequest.of(0, 10, Sort.by(Direction.ASC, "doc:street"))
        );

        assertThat(result.toList()).hasSize(1);
        assertThat(result.toList().get(0).id().getId()).isEqualTo(document1.id().getId());
    }

    @Test
    @WithMockUser(username = USERNAME, authorities = FULL_ACCESS_ROLE)
    void shouldSearchForOpenCases() {
        documentRepository.deleteAllInBatch();

        var document1 = createDocument("{\"street\": \"Alpaccalaan\"}").resultingDocument().orElseThrow();
        var document2 = createDocument("{\"street\": \"Baarnseweg\"}").resultingDocument().orElseThrow();
        var document3 = createDocument("{\"street\": \"Comeniuslaan\"}").resultingDocument().orElseThrow();

        mockTeamFindByKey("some-team", "Some Team");

        runWithoutAuthorization(() -> {
            documentService.assignUserToDocument(document2.id().getId(), USER_ID);
            documentService.assignTeamToDocument(document3.id().getId(), "some-team");
            return null;
        });

        var searchRequest = new AdvancedSearchRequest()
            .assigneeFilter(AssigneeFilter.OPEN);

        var result = documentSearchService.search(
            definition.id().name(),
            BlueprintType.CASE,
            searchRequest,
            PageRequest.of(0, 10, Sort.by(Direction.ASC, "doc:street"))
        );

        assertThat(result.toList()).hasSize(1);
        assertThat(result.toList().get(0).id().getId()).isEqualTo(document1.id().getId());
    }

    @Test
    @WithMockUser(username = USERNAME, authorities = FULL_ACCESS_ROLE)
    void shouldSearchForMyCases() {
        documentRepository.deleteAllInBatch();

        var document1 = createDocument("{\"street\": \"Alpaccalaan\"}").resultingDocument().orElseThrow();
        var document2 = createDocument("{\"street\": \"Baarnseweg\"}").resultingDocument().orElseThrow();
        var document3 = createDocument("{\"street\": \"Comeniuslaan\"}").resultingDocument().orElseThrow();
        var document4 = createDocument("{\"street\": \"Dennenlaan\"}").resultingDocument().orElseThrow();
        var document5 = createDocument("{\"street\": \"Edelweiss\"}").resultingDocument().orElseThrow();

        when(teamManagementService.findTeamKeysByUsername(USERNAME)).thenReturn(List.of("team1"));
        mockTeamFindByKey("team1", "Team 1");
        mockTeamFindByKey("team2", "Team 2");

        runWithoutAuthorization(() -> {
            documentService.unassignUserFromDocument(document1.id().getId());
            documentService.assignUserToDocument(document2.id().getId(), USERNAME);
            documentService.assignTeamToDocument(document3.id().getId(), "team1");
            documentService.assignTeamToDocument(document4.id().getId(), "team1");
            documentService.assignUserToDocument(document4.id().getId(), USERNAME);
            documentService.assignTeamToDocument(document5.id().getId(), "team2");
            return null;
        });

        var searchRequest = new AdvancedSearchRequest()
            .assigneeFilter(AssigneeFilter.MINE);

        var result = documentSearchService.search(
            definition.id().name(),
            BlueprintType.CASE,
            searchRequest,
            PageRequest.of(0, 10, Sort.by(Direction.ASC, "doc:street"))
        );

        assertThat(result.toList()).hasSize(2);
        List<UUID> resultIds = result.getContent().stream().map(d -> d.id().getId()).toList();
        assertThat(resultIds).containsExactly(document2.id().getId(), document4.id().getId());
    }

    @Test
    @WithMockUser(username = USERNAME, authorities = FULL_ACCESS_ROLE)
    void shouldSearchForAll() {
        documentRepository.deleteAllInBatch();

        var document1 = createDocument("{\"street\": \"Alpaccalaan\"}").resultingDocument().orElseThrow();
        var document2 = createDocument("{\"street\": \"Baarnseweg\"}").resultingDocument().orElseThrow();
        var document3 = createDocument("{\"street\": \"Comeniuslaan\"}").resultingDocument().orElseThrow();

        runWithoutAuthorization(() -> {
            documentService.assignUserToDocument(
                document2.id().getId(),
                USER_ID
            );
            return null;
        });

        var searchRequest = new AdvancedSearchRequest()
            .assigneeFilter(AssigneeFilter.ALL);

        var result = documentSearchService.search(
            definition.id().name(),
            BlueprintType.CASE,
            searchRequest,
            PageRequest.of(0, 10, Sort.by(Direction.ASC, "doc:street"))
        );

        assertThat(result.toList()).hasSize(3);
        assertThat(result.toList().get(0).id().getId()).isEqualTo(document1.id().getId());
        assertThat(result.toList().get(1).id().getId()).isEqualTo(document2.id().getId());
        assertThat(result.toList().get(2).id().getId()).isEqualTo(document3.id().getId());
    }

    @Test
    @WithMockUser(username = USERNAME, authorities = FULL_ACCESS_ROLE)
    void shouldSearchForStatus() {
        documentRepository.deleteAllInBatch();

        var document1 = createDocument("{\"street\": \"Alpaccalaan\"}").resultingDocument().orElseThrow();
        var document2 = createDocument("{\"street\": \"Baarnseweg\"}").resultingDocument().orElseThrow();
        var document3 = createDocument("{\"street\": \"Comeniuslaan\"}").resultingDocument().orElseThrow();

        runWithoutAuthorization(() -> {
                documentService.setInternalStatus(document1.id(), "started");
                documentService.setInternalStatus(document3.id(), "closed");
                return null;
            }
        );

        var searchRequest = new AdvancedSearchRequest()
            .statusFilter("started")
            .statusFilter(null);

        var result = documentSearchService.search(
            definition.id().name(),
            BlueprintType.CASE,
            searchRequest,
            PageRequest.of(0, 10, Sort.by(Direction.ASC, "doc:street"))
        );

        assertThat(result.toList()).hasSize(2);
        List<Document.Id> documentIds = result.map(Document::id).stream().collect(Collectors.toList());
        assertThat(documentIds).containsExactlyInAnyOrder(document1.id(), document2.id());
    }

    @Test
    @WithMockUser(username = USERNAME, authorities = FULL_ACCESS_ROLE)
    void shouldEmitOutboxEventWhenListing() throws JacksonException {
        documentRepository.deleteAllInBatch();

        var documents = Stream.of("Alpaccalaan", "Baarnseweg", "Comeniuslaan").map(street ->
            createDocument("{\"street\": \"" + street + "\"}").resultingDocument().get()
        ).toList();

        var searchRequest = new AdvancedSearchRequest()
            .assigneeFilter(AssigneeFilter.ALL);

        reset(outboxService);

        var result = documentSearchService.search(
            definition.id().name(),
            BlueprintType.CASE,
            searchRequest,
            PageRequest.of(0, 10, Sort.by(Direction.ASC, "doc:street"))
        );

        assertThat(result.toList()).hasSize(3);

        final ArgumentCaptor<Supplier<BaseEvent>> eventCaptor = ArgumentCaptor.forClass(Supplier.class);
        verify(outboxService, atLeastOnce()).send(eventCaptor.capture());
        List<BaseEvent> documentsListedEvents = eventCaptor.getAllValues().stream()
            .map(Supplier::get)
            .filter(baseEvent -> baseEvent instanceof DocumentsListed)
            .toList();

        assertThat(documentsListedEvents).hasSize(1);
        DocumentsListed documentsListed = (DocumentsListed) documentsListedEvents.stream().findFirst().orElseThrow();
        String resultJson = objectMapper.writeValueAsString(documentsListed.getResult());
        documents.forEach(document -> {
            assertThat(resultJson).contains("\"" + document.id() + "\"");
        });
    }

    @Test
    @WithMockUser(username = USERNAME, authorities = FULL_ACCESS_ROLE)
    void shouldSearchWithSearchRequestAndFromDateValueWithZoneOffset() {
        try (MockedStatic<RequestHelper> mocked = Mockito.mockStatic(RequestHelper.class, Mockito.CALLS_REAL_METHODS)) {
            // set UTC offset of request to +02:00
            mocked.when(RequestHelper::getZoneOffset).thenReturn(ZoneOffset.of("+02:00"));

            documentRepository.deleteAllInBatch();

            // document's build date is 1st of January 22:30 UTC+0
            createDocument("{\"buildDate\": \"2024-01-01T22:30:00\"}").resultingDocument().orElseThrow();

            var request = new SearchWithConfigRequest();

            var filter = new SearchWithConfigRequest.SearchWithConfigFilter();
            filter.setKey("buildDate");
            /*
            searching for document's build date on 2nd of January 00:00 UTC+2,
            which will correspond to time range 1st of January 22:00 UTC+0 <-> 2nd of January 22:00 UTC+0
             */
            filter.setValues(List.of("2024-01-02"));

            request.setOtherFilters(List.of(filter));

            var result = documentSearchService.search(
                definition.id().name(),
                BlueprintType.CASE,
                request,
                PageRequest.of(0, 10)
            );

            assertThat(result).isNotNull();
            /*
            should still return the single document with buildDate on 1st of January 2024 22:30,
            because 2nd of January 00:00 UTC+2 is mapped to 1st of January 22:00 UTC+0 <-> 2nd of January 22:00 UTC+0,
            and the singe document's buildDate falls within this range
            */
            assertThat(result.getTotalElements()).isEqualTo(1);
        }
    }

    @Test
    @WithMockUser(username = USERNAME, authorities = FULL_ACCESS_ROLE)
    void shouldSearchWithSearchRequestAndFromDateRangeWithZoneOffset() {
        try (MockedStatic<RequestHelper> mocked = Mockito.mockStatic(RequestHelper.class, Mockito.CALLS_REAL_METHODS)) {
            // set UTC offset of request to +02:00
            mocked.when(RequestHelper::getZoneOffset).thenReturn(ZoneOffset.of("+02:00"));

            documentRepository.deleteAllInBatch();

            /*
            documents build dates are:
            - 1st of January 22:30 UTC+0
            - 2nd January 14:30 UTC+0
            - 2nd January 23:30 UTC+0
            - 4th January 01:30 UTC+0
            - 4th  January 22:30 UTC+0
             */
            createDocument("{\"buildDate\": \"2024-01-01T22:30:00\"}").resultingDocument().orElseThrow();
            createDocument("{\"buildDate\": \"2024-01-02T14:30:00\"}").resultingDocument().orElseThrow();
            createDocument("{\"buildDate\": \"2024-01-02T23:30:00\"}").resultingDocument().orElseThrow();
            createDocument("{\"buildDate\": \"2024-01-04T01:30:00\"}").resultingDocument().orElseThrow();
            createDocument("{\"buildDate\": \"2024-01-04T22:30:00\"}").resultingDocument().orElseThrow();

            var request = new SearchWithConfigRequest();

            var filter = new SearchWithConfigRequest.SearchWithConfigFilter();
            filter.setKey("buildDates");
            /*
            Searching for documents with build date between 2nd of January 00:00 UTC+2 and 4th of January 00:00 UTC+2,
            which will correspond to time range 1st of January 22:00 UTC+0 <-> 4th of January 22:00 UTC+0.
            To the tail end of the range, 1 day is added, because the user is looking for a range up to and including the latter date.
             */
            filter.setRangeFrom("2024-01-02");
            filter.setRangeTo("2024-01-04");

            request.setOtherFilters(List.of(filter));

            var result = documentSearchService.search(
                definition.id().name(),
                BlueprintType.CASE,
                request,
                PageRequest.of(0, 10)
            );

            assertThat(result).isNotNull();
            /*
            should return 4 of out of 5 mocked documents.
            */
            assertThat(result.getTotalElements()).isEqualTo(4);
        }
    }


    private CreateDocumentResult createDocument(String content) {
        var documentContent = new JsonDocumentContent(content);

        return runWithoutAuthorization(
            () -> documentService.createDocument(
                new NewDocumentRequest(
                    definition.id().name(),
                    definition.id().caseDefinitionId().getKey(),
                    definition.id().caseDefinitionId().getVersionTag().getVersion(),
                    documentContent.asJson()
                )
            )
        );
    }

    // Compared as text because UUID.compareTo treats the bits as signed, where the database orders them unsigned
    private List<String> searchDocumentIds(Pageable pageable) {
        return documentSearchService.search(new SearchRequest(), BlueprintType.CASE, pageable)
            .getContent().stream()
            .map(document -> document.id().getId().toString())
            .collect(Collectors.toList());
    }

    private void mockTeamFindByKey(String key, String title) {
        when(teamManagementService.findByKey(key)).thenReturn(new com.ritense.valtimo.contract.authentication.Team() {
            @Override public String getKey() { return key; }
            @Override public String getTitle() { return title; }
        });
    }

    @Test
    @WithMockUser(username = USERNAME, authorities = FULL_ACCESS_ROLE)
    void globalSearchOnDocFieldWithLikeMatchTypeShouldUseWildcards() {
        documentRepository.deleteAllInBatch();
        searchFieldRepository.deleteAllByIdCaseDefinitionKey(definition.id().name());

        var searchField = new SearchField(
            "street", "doc:street", SearchFieldDataType.TEXT,
            SearchFieldFieldType.SINGLE, SearchFieldMatchType.LIKE, null, 0, "Street"
        );
        var searchFieldId = SearchFieldId.newId(definition.id().name()).newIdentity();
        searchField.setId(searchFieldId);
        searchFieldRepository.save(searchField);

        createDocument("{\"street\": \"Funenpark\"}");
        createDocument("{\"street\": \"Keizersgracht\"}");

        var searchRequest = new AdvancedSearchRequest()
            .globalSearchFilter("funen");

        var result = documentSearchService.search(
            definition.id().name(),
            BlueprintType.CASE,
            searchRequest,
            Pageable.unpaged()
        );

        assertThat(result.getTotalElements()).isEqualTo(1);
    }

    @Test
    @WithMockUser(username = USERNAME, authorities = FULL_ACCESS_ROLE)
    void globalSearchOnDocFieldWithExactMatchTypeShouldNotUseWildcards() {
        documentRepository.deleteAllInBatch();
        searchFieldRepository.deleteAllByIdCaseDefinitionKey(definition.id().name());

        var searchField = new SearchField(
            "street", "doc:street", SearchFieldDataType.TEXT,
            SearchFieldFieldType.SINGLE, SearchFieldMatchType.EXACT, null, 0, "Street"
        );
        var searchFieldId = SearchFieldId.newId(definition.id().name()).newIdentity();
        searchField.setId(searchFieldId);
        searchFieldRepository.save(searchField);

        createDocument("{\"street\": \"Funenpark\"}");
        createDocument("{\"street\": \"Keizersgracht\"}");

        var searchRequest = new AdvancedSearchRequest()
            .globalSearchFilter("funen");

        var result = documentSearchService.search(
            definition.id().name(),
            BlueprintType.CASE,
            searchRequest,
            Pageable.unpaged()
        );

        assertThat(result.getTotalElements()).isEqualTo(0);
    }

    @Test
    @WithMockUser(username = USERNAME, authorities = FULL_ACCESS_ROLE)
    void globalSearchOnDocFieldWithExactMatchTypeShouldFindExactMatch() {
        documentRepository.deleteAllInBatch();
        searchFieldRepository.deleteAllByIdCaseDefinitionKey(definition.id().name());

        var searchField = new SearchField(
            "street", "doc:street", SearchFieldDataType.TEXT,
            SearchFieldFieldType.SINGLE, SearchFieldMatchType.EXACT, null, 0, "Street"
        );
        var searchFieldId = SearchFieldId.newId(definition.id().name()).newIdentity();
        searchField.setId(searchFieldId);
        searchFieldRepository.save(searchField);

        createDocument("{\"street\": \"Funenpark\"}");
        createDocument("{\"street\": \"Keizersgracht\"}");

        var searchRequest = new AdvancedSearchRequest()
            .globalSearchFilter("Funenpark");

        var result = documentSearchService.search(
            definition.id().name(),
            BlueprintType.CASE,
            searchRequest,
            Pageable.unpaged()
        );

        assertThat(result.getTotalElements()).isEqualTo(1);
    }

    @Test
    @WithMockUser(username = USERNAME, authorities = FULL_ACCESS_ROLE)
    void globalSearchOnCaseFieldWithLikeMatchTypeShouldUseWildcards() {
        documentRepository.deleteAllInBatch();
        searchFieldRepository.deleteAllByIdCaseDefinitionKey(definition.id().name());

        var searchField = new SearchField(
            "assignee", "case:assigneeFullName", SearchFieldDataType.TEXT,
            SearchFieldFieldType.SINGLE, SearchFieldMatchType.LIKE, null, 0, "Assignee"
        );
        var searchFieldId = SearchFieldId.newId(definition.id().name()).newIdentity();
        searchField.setId(searchFieldId);
        searchFieldRepository.save(searchField);

        var document1 = (JsonSchemaDocument) createDocument("{}").resultingDocument().orElseThrow();
        var document2 = (JsonSchemaDocument) createDocument("{}").resultingDocument().orElseThrow();
        document1.setAssignee("1111", "John Smith");
        document2.setAssignee("2222", "Jane Doe");
        documentRepository.saveAll(List.of(document1, document2));

        var searchRequest = new AdvancedSearchRequest()
            .globalSearchFilter("john");

        var result = documentSearchService.search(
            definition.id().name(),
            BlueprintType.CASE,
            searchRequest,
            Pageable.unpaged()
        );

        assertThat(result.getTotalElements()).isEqualTo(1);
        assertThat(result.getContent().get(0).assigneeFullName()).isEqualTo("John Smith");
    }

    @Test
    @WithMockUser(username = USERNAME, authorities = FULL_ACCESS_ROLE)
    void globalSearchOnCaseFieldWithExactMatchTypeShouldNotUseWildcards() {
        documentRepository.deleteAllInBatch();
        searchFieldRepository.deleteAllByIdCaseDefinitionKey(definition.id().name());

        var searchField = new SearchField(
            "assignee", "case:assigneeFullName", SearchFieldDataType.TEXT,
            SearchFieldFieldType.SINGLE, SearchFieldMatchType.EXACT, null, 0, "Assignee"
        );
        var searchFieldId = SearchFieldId.newId(definition.id().name()).newIdentity();
        searchField.setId(searchFieldId);
        searchFieldRepository.save(searchField);

        var document1 = (JsonSchemaDocument) createDocument("{}").resultingDocument().orElseThrow();
        var document2 = (JsonSchemaDocument) createDocument("{}").resultingDocument().orElseThrow();
        document1.setAssignee("1111", "John Smith");
        document2.setAssignee("2222", "Jane Doe");
        documentRepository.saveAll(List.of(document1, document2));

        var searchRequest = new AdvancedSearchRequest()
            .globalSearchFilter("john");

        var result = documentSearchService.search(
            definition.id().name(),
            BlueprintType.CASE,
            searchRequest,
            Pageable.unpaged()
        );

        assertThat(result.getTotalElements()).isEqualTo(0);
    }

    @Test
    @WithMockUser(username = USERNAME, authorities = FULL_ACCESS_ROLE)
    void globalSearchOnCaseFieldWithExactMatchTypeShouldFindExactMatchWithSingleWord() {
        documentRepository.deleteAllInBatch();
        searchFieldRepository.deleteAllByIdCaseDefinitionKey(definition.id().name());

        var searchField = new SearchField(
            "assignee", "case:assigneeFullName", SearchFieldDataType.TEXT,
            SearchFieldFieldType.SINGLE, SearchFieldMatchType.EXACT, null, 0, "Assignee"
        );
        var searchFieldId = SearchFieldId.newId(definition.id().name()).newIdentity();
        searchField.setId(searchFieldId);
        searchFieldRepository.save(searchField);

        var document1 = (JsonSchemaDocument) createDocument("{}").resultingDocument().orElseThrow();
        var document2 = (JsonSchemaDocument) createDocument("{}").resultingDocument().orElseThrow();
        document1.setAssignee("1111", "active");
        document2.setAssignee("2222", "inactive");
        documentRepository.saveAll(List.of(document1, document2));

        var searchRequest = new AdvancedSearchRequest()
            .globalSearchFilter("active");

        var result = documentSearchService.search(
            definition.id().name(),
            BlueprintType.CASE,
            searchRequest,
            Pageable.unpaged()
        );

        assertThat(result.getTotalElements()).isEqualTo(1);
        assertThat(result.getContent().get(0).assigneeFullName()).isEqualTo("active");
    }

    @Test
    @WithMockUser(username = USERNAME, authorities = FULL_ACCESS_ROLE)
    void globalSearchWithMixedLikeAndExactCaseFieldsShouldRespectMatchTypes() {
        documentRepository.deleteAllInBatch();
        searchFieldRepository.deleteAllByIdCaseDefinitionKey(definition.id().name());

        var likeField = new SearchField(
            "assignee", "case:assigneeFullName", SearchFieldDataType.TEXT,
            SearchFieldFieldType.SINGLE, SearchFieldMatchType.LIKE, null, 0, "Assignee"
        );
        var likeFieldId = SearchFieldId.newId(definition.id().name()).newIdentity();
        likeField.setId(likeFieldId);

        var exactField = new SearchField(
            "createdBy", "case:createdBy", SearchFieldDataType.TEXT,
            SearchFieldFieldType.SINGLE, SearchFieldMatchType.EXACT, null, 1, "Created By"
        );
        var exactFieldId = SearchFieldId.newId(definition.id().name()).newIdentity();
        exactField.setId(exactFieldId);

        searchFieldRepository.saveAll(List.of(likeField, exactField));

        var document1 = (JsonSchemaDocument) createDocument("{}").resultingDocument().orElseThrow();
        var document2 = (JsonSchemaDocument) createDocument("{}").resultingDocument().orElseThrow();
        document1.setAssignee("1111", "John Smith");
        document2.setAssignee("2222", "Jane Doe");
        documentRepository.saveAll(List.of(document1, document2));

        var searchRequest = new AdvancedSearchRequest()
            .globalSearchFilter("john");

        var result = documentSearchService.search(
            definition.id().name(),
            BlueprintType.CASE,
            searchRequest,
            Pageable.unpaged()
        );

        assertThat(result.getTotalElements()).isEqualTo(1);
        assertThat(result.getContent().get(0).assigneeFullName()).isEqualTo("John Smith");
    }

    @Test
    @WithMockUser(username = USERNAME, authorities = FULL_ACCESS_ROLE)
    void multipleSearchTermsWithMixedDocAndCaseFieldsShouldMatchAllTerms() {
        documentRepository.deleteAllInBatch();
        searchFieldRepository.deleteAllByIdCaseDefinitionKey(definition.id().name());

        var streetField = new SearchField(
            "street", "doc:street", SearchFieldDataType.TEXT,
            SearchFieldFieldType.SINGLE, SearchFieldMatchType.LIKE, null, 0, "Street"
        );
        var streetFieldId = SearchFieldId.newId(definition.id().name()).newIdentity();
        streetField.setId(streetFieldId);

        var assigneeField = new SearchField(
            "assignee", "case:assigneeFullName", SearchFieldDataType.TEXT,
            SearchFieldFieldType.SINGLE, SearchFieldMatchType.LIKE, null, 1, "Assignee"
        );
        var assigneeFieldId = SearchFieldId.newId(definition.id().name()).newIdentity();
        assigneeField.setId(assigneeFieldId);

        searchFieldRepository.saveAll(List.of(streetField, assigneeField));

        var doc1 = (JsonSchemaDocument) createDocument("{\"street\": \"Funenpark\"}").resultingDocument().orElseThrow();
        doc1.setAssignee("1111", "John Smith");
        var doc2 = (JsonSchemaDocument) createDocument("{\"street\": \"Keizersgracht\"}").resultingDocument().orElseThrow();
        doc2.setAssignee("2222", "John Doe");
        var doc3 = (JsonSchemaDocument) createDocument("{\"street\": \"Funenpark\"}").resultingDocument().orElseThrow();
        doc3.setAssignee("3333", "Jane Doe");
        documentRepository.saveAll(List.of(doc1, doc2, doc3));

        var searchRequest = new AdvancedSearchRequest()
            .globalSearchFilter("funen john");

        var result = documentSearchService.search(
            definition.id().name(),
            BlueprintType.CASE,
            searchRequest,
            Pageable.unpaged()
        );

        assertThat(result.getTotalElements()).isEqualTo(1);
        assertThat(result.getContent().get(0).assigneeFullName()).isEqualTo("John Smith");
    }

    @Test
    @WithMockUser(username = USERNAME, authorities = FULL_ACCESS_ROLE)
    void multipleSearchTermsWithExactDocFieldShouldRequireExactMatchForEachTerm() {
        documentRepository.deleteAllInBatch();
        searchFieldRepository.deleteAllByIdCaseDefinitionKey(definition.id().name());

        var streetField = new SearchField(
            "street", "doc:street", SearchFieldDataType.TEXT,
            SearchFieldFieldType.SINGLE, SearchFieldMatchType.EXACT, null, 0, "Street"
        );
        var streetFieldId = SearchFieldId.newId(definition.id().name()).newIdentity();
        streetField.setId(streetFieldId);

        var userInfoField = new SearchField(
            "userInfo", "doc:userInfo", SearchFieldDataType.TEXT,
            SearchFieldFieldType.SINGLE, SearchFieldMatchType.EXACT, null, 1, "User Info"
        );
        var userInfoFieldId = SearchFieldId.newId(definition.id().name()).newIdentity();
        userInfoField.setId(userInfoFieldId);

        searchFieldRepository.saveAll(List.of(streetField, userInfoField));

        createDocument("{\"street\": \"active\", \"userInfo\": \"urgent\"}");
        createDocument("{\"street\": \"active\", \"userInfo\": \"normal\"}");
        createDocument("{\"street\": \"inactive\", \"userInfo\": \"urgent\"}");

        var searchRequest = new AdvancedSearchRequest()
            .globalSearchFilter("active urgent");

        var result = documentSearchService.search(
            definition.id().name(),
            BlueprintType.CASE,
            searchRequest,
            Pageable.unpaged()
        );

        assertThat(result.getTotalElements()).isEqualTo(1);
    }

    @Test
    @WithMockUser(username = USERNAME, authorities = FULL_ACCESS_ROLE)
    void multipleSearchTermsWithMixedLikeAndExactFieldsShouldApplyCorrectMatching() {
        documentRepository.deleteAllInBatch();
        searchFieldRepository.deleteAllByIdCaseDefinitionKey(definition.id().name());

        var streetField = new SearchField(
            "street", "doc:street", SearchFieldDataType.TEXT,
            SearchFieldFieldType.SINGLE, SearchFieldMatchType.LIKE, null, 0, "Street"
        );
        var streetFieldId = SearchFieldId.newId(definition.id().name()).newIdentity();
        streetField.setId(streetFieldId);

        var userInfoField = new SearchField(
            "userInfo", "doc:userInfo", SearchFieldDataType.TEXT,
            SearchFieldFieldType.SINGLE, SearchFieldMatchType.EXACT, null, 1, "User Info"
        );
        var userInfoFieldId = SearchFieldId.newId(definition.id().name()).newIdentity();
        userInfoField.setId(userInfoFieldId);

        searchFieldRepository.saveAll(List.of(streetField, userInfoField));

        createDocument("{\"street\": \"Funenpark\", \"userInfo\": \"active\"}");
        createDocument("{\"street\": \"Keizersgracht\", \"userInfo\": \"active\"}");
        createDocument("{\"street\": \"Funenpark\", \"userInfo\": \"inactive\"}");

        var searchRequestLikeAndExact = new AdvancedSearchRequest()
            .globalSearchFilter("funen active");

        var resultLikeAndExact = documentSearchService.search(
            definition.id().name(),
            BlueprintType.CASE,
            searchRequestLikeAndExact,
            Pageable.unpaged()
        );
        assertThat(resultLikeAndExact.getTotalElements()).isEqualTo(1);

        var searchRequestPartialExactFails = new AdvancedSearchRequest()
            .globalSearchFilter("funen act");

        var resultPartialExactFails = documentSearchService.search(
            definition.id().name(),
            BlueprintType.CASE,
            searchRequestPartialExactFails,
            Pageable.unpaged()
        );
        assertThat(resultPartialExactFails.getTotalElements()).isEqualTo(0);
    }

    @Test
    @WithMockUser(username = USERNAME, authorities = FULL_ACCESS_ROLE)
    void multiTermSearchWhereEachTermMatchesDifferentFieldGroupShouldFindDocument() {
        documentRepository.deleteAllInBatch();
        searchFieldRepository.deleteAllByIdCaseDefinitionKey(definition.id().name());

        var streetField = new SearchField(
            "street", "doc:street", SearchFieldDataType.TEXT,
            SearchFieldFieldType.SINGLE, SearchFieldMatchType.LIKE, null, 0, "Street"
        );
        var streetFieldId = SearchFieldId.newId(definition.id().name()).newIdentity();
        streetField.setId(streetFieldId);

        var buildDateField = new SearchField(
            "buildDate", "doc:buildDate", SearchFieldDataType.TEXT,
            SearchFieldFieldType.SINGLE, SearchFieldMatchType.EXACT, null, 1, "Build Date"
        );
        var buildDateFieldId = SearchFieldId.newId(definition.id().name()).newIdentity();
        buildDateField.setId(buildDateFieldId);

        searchFieldRepository.saveAll(List.of(streetField, buildDateField));

        createDocument("{\"street\": \"Funenpark\", \"buildDate\": \"2024\"}");
        createDocument("{\"street\": \"Keizersgracht\", \"buildDate\": \"2023\"}");
        createDocument("{\"street\": \"Alexanderplein\", \"buildDate\": \"2024\"}");

        var searchRequest = new AdvancedSearchRequest()
            .globalSearchFilter("funen 2024");

        var result = documentSearchService.search(
            definition.id().name(),
            BlueprintType.CASE,
            searchRequest,
            Pageable.unpaged()
        );

        assertThat(result.getTotalElements()).isEqualTo(1);
    }
}
