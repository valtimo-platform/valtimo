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

package com.ritense.case.service

import com.ritense.valueresolver.ValueResolverFactory
import org.springframework.beans.factory.config.BeanPostProcessor
import org.springframework.jdbc.datasource.DelegatingDataSource
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Proxy
import java.sql.Connection
import java.util.function.Function
import javax.sql.DataSource

class ThreadConnectionCounter : BeanPostProcessor {

    private val held = ThreadLocal.withInitial { 0 }

    fun heldByCurrentThread(): Int = held.get()

    override fun postProcessAfterInitialization(bean: Any, beanName: String): Any =
        if (bean is DataSource && bean !is CountingDataSource) CountingDataSource(bean) else bean

    private inner class CountingDataSource(target: DataSource) : DelegatingDataSource(target) {
        override fun getConnection(): Connection = track(super.getConnection())

        override fun getConnection(username: String, password: String): Connection =
            track(super.getConnection(username, password))
    }

    private fun track(connection: Connection): Connection {
        held.set(held.get() + 1)
        var closed = false
        return Proxy.newProxyInstance(
            Connection::class.java.classLoader,
            arrayOf(Connection::class.java)
        ) { _, method, args ->
            if (method.name == "close" && !closed) {
                closed = true
                held.set(held.get() - 1)
            }
            try {
                method.invoke(connection, *(args ?: emptyArray()))
            } catch (e: InvocationTargetException) {
                throw e.targetException
            }
        } as Connection
    }
}

class ConnectionCountingValueResolverFactory(
    private val counter: ThreadConnectionCounter
) : ValueResolverFactory {

    private var baseline = 0

    var maxConnectionsAddedDuringResolution = 0
        private set

    fun startCounting() {
        baseline = counter.heldByCurrentThread()
        maxConnectionsAddedDuringResolution = 0
    }

    override fun supportedPrefix(): String = "connections"

    override fun createResolver(documentId: String): Function<String, Any?> {
        maxConnectionsAddedDuringResolution =
            maxOf(maxConnectionsAddedDuringResolution, counter.heldByCurrentThread() - baseline)
        return Function { "counted" }
    }
}
