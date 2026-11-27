/*
 * Copyright 2015-2024 Ritense BV, the Netherlands.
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

package com.ritense.valtimo.config;

import com.ritense.valtimo.contract.json.MapperSingleton;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.jackson.autoconfigure.JsonFactoryBuilderCustomizer;
import org.springframework.boot.jackson.autoconfigure.JsonMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import tools.jackson.core.json.JsonFactoryBuilder;
import tools.jackson.datatype.hibernate7.Hibernate7Module;
import tools.jackson.module.blackbird.BlackbirdModule;

@AutoConfiguration
public class JacksonConfiguration {

    @Bean
    public JsonMapperBuilderCustomizer valtimoJsonMapperBuilderCustomizer() {
        return MapperSingleton.INSTANCE.getCustomizer();
    }

    /*
     * spring.jackson.use-jackson2-defaults only reaches the mapper; this gives the factory Jackson 2's stream features.
     */
    @Bean
    public JsonFactoryBuilderCustomizer jackson2DefaultsJsonFactoryBuilderCustomizer() {
        return JsonFactoryBuilder::configureForJackson2;
    }

    /*
     * Support for Hibernate types in Jackson.
     */
    @Bean
    public Hibernate7Module hibernateModule() {
        return new Hibernate7Module();
    }

    /*
     * Jackson Blackbird module to speed up serialization/deserialization.
     */
    @Bean
    public BlackbirdModule blackbirdModule() {
        return new BlackbirdModule();
    }
}
