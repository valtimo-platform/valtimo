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

package com.ritense.valtimo.scheduling

import com.ritense.valtimo.BaseIntegrationTest
import net.javacrumbs.shedlock.core.LockConfiguration
import net.javacrumbs.shedlock.core.LockProvider
import net.javacrumbs.shedlock.provider.jdbctemplate.JdbcTemplateLockProvider
import net.javacrumbs.shedlock.spring.annotation.EnableSchedulerLock
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.within
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.springframework.aop.support.AopUtils
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.runner.ApplicationContextRunner
import org.springframework.context.ApplicationContext
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.datasource.DataSourceTransactionManager
import org.springframework.transaction.support.TransactionTemplate
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit
import java.util.TimeZone
import java.util.UUID
import javax.sql.DataSource

class ShedLockIntTest : BaseIntegrationTest() {

    @Autowired
    lateinit var lockProvider: LockProvider

    @Autowired
    lateinit var dataSource: DataSource

    @Autowired
    lateinit var applicationContext: ApplicationContext

    private val jdbcTemplate by lazy { JdbcTemplate(dataSource) }
    // Connections don't auto-commit
    private val transaction by lazy { TransactionTemplate(DataSourceTransactionManager(dataSource)) }
    private val name = "shedlock-int-test-" + UUID.randomUUID().toString().take(8)

    @AfterEach
    fun removeLock() {
        write("DELETE FROM shedlock WHERE name = ?", name)
    }

    @Test
    fun `a lock is stored in UTC and blocks another instance until it is released`() {
        val lock = lockProvider.lock(LockConfiguration(Instant.now(), name, Duration.ofMinutes(1), Duration.ZERO))

        assertThat(lock).isPresent
        assertThat(lockUntil()).isCloseTo(utcNow().plusMinutes(1), within(5, ChronoUnit.SECONDS))
        assertThat(otherInstance().lock(lockConfiguration())).isEmpty

        lock.get().unlock()

        assertThat(otherInstance().lock(lockConfiguration())).isPresent
        assertThat(lockedBy()).isEqualTo(OTHER_INSTANCE)
    }

    @Test
    fun `a lock row written by Valtimo 13 blocks this version until it expires`() {
        write(
            "INSERT INTO shedlock (name, lock_until, locked_at, locked_by) VALUES (?, ?, ?, ?)",
            name, utcNow().plusMinutes(1), utcNow(), "valtimo-13"
        )

        assertThat(lockProvider.lock(lockConfiguration())).isEmpty

        write("UPDATE shedlock SET lock_until = ? WHERE name = ?", utcNow().minusSeconds(1), name)

        assertThat(lockProvider.lock(lockConfiguration())).isPresent
        assertThat(lockedBy()).isNotEqualTo("valtimo-13")
    }

    @Test
    fun `a SchedulerLock method skips its run while another instance holds the lock`() {
        ApplicationContextRunner()
            .withParent(applicationContext)
            .withUserConfiguration(LockedJobConfiguration::class.java)
            .withPropertyValues("test.shedlock.name=$name")
            .run { context ->
                val job = context.getBean(LockedJob::class.java)
                assertThat(AopUtils.isAopProxy(job)).isTrue()

                val otherInstanceLock = otherInstance().lock(lockConfiguration()).orElseThrow()
                job.run()
                assertThat(job.runs).isZero()

                otherInstanceLock.unlock()
                job.run()
                assertThat(job.runs).isOne()
                assertThat(lockedBy()).isNotEqualTo(OTHER_INSTANCE)
            }
    }

    private fun write(sql: String, vararg args: Any) {
        transaction.executeWithoutResult { jdbcTemplate.update(sql, *args) }
    }

    private fun lockConfiguration() = LockConfiguration(Instant.now(), name, Duration.ofMinutes(1), Duration.ZERO)

    private fun otherInstance(): LockProvider = JdbcTemplateLockProvider(
        JdbcTemplateLockProvider.Configuration.builder()
            .withJdbcTemplate(jdbcTemplate)
            .withTimeZone(TimeZone.getTimeZone(ZoneOffset.UTC))
            .withLockedByValue(OTHER_INSTANCE)
            .build()
    )

    private fun utcNow(): LocalDateTime = LocalDateTime.now(ZoneOffset.UTC)

    private fun lockUntil(): LocalDateTime =
        jdbcTemplate.queryForObject("SELECT lock_until FROM shedlock WHERE name = ?", LocalDateTime::class.java, name)!!

    private fun lockedBy(): String? =
        jdbcTemplate.queryForObject("SELECT locked_by FROM shedlock WHERE name = ?", String::class.java, name)

    @Configuration
    @EnableSchedulerLock(defaultLockAtMostFor = "PT30S")
    open class LockedJobConfiguration {
        @Bean
        open fun lockedJob() = LockedJob()
    }

    open class LockedJob {
        // Open, so reads go through the proxy to the target
        open var runs = 0

        @SchedulerLock(name = "\${test.shedlock.name}", lockAtMostFor = "PT1M")
        open fun run() {
            runs++
        }
    }

    companion object {
        private const val OTHER_INSTANCE = "other-instance"
    }
}
