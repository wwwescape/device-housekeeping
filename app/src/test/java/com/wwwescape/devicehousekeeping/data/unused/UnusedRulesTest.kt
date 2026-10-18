package com.wwwescape.devicehousekeeping.data.unused

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UnusedRulesTest {

    private val day = 24L * 60 * 60 * 1000
    private val minute = 60_000L
    private val now = 1_000 * day
    private val records = now - 600 * day

    private fun app(
        installedDaysAgo: Int = 300,
        openedDaysAgo: Int? = null,
        months: List<Long> = emptyList(),
    ) = AppFacts(
        packageName = "com.example.app",
        label = "Example",
        installedAt = now - installedDaysAgo * day,
        lastOpened = openedDaysAgo?.let { now - it * day },
        months = months,
    )

    private fun idle(app: AppFacts, recordsFrom: Long = records) = UnusedRules.idle(app, now, recordsFrom)

    private fun judge(app: AppFacts, dataBytes: Long = 0) =
        UnusedRules.judge(app, requireNotNull(idle(app)), dataBytes, now)

    @Test
    fun `an app opened this month is in use`() {
        assertNull(idle(app(openedDaysAgo = 5, months = listOf(minute))))
    }

    @Test
    fun `a new app is left alone until there is something to judge`() {
        assertNull(idle(app(installedDaysAgo = 10)))
        assertEquals(Idleness.NEVER_OPENED, idle(app(installedDaysAgo = 40))?.kind)
    }

    @Test
    fun `short records are not proof that an old app is unused`() {
        assertNull(idle(app(installedDaysAgo = 300), recordsFrom = now - 10 * day))
    }

    @Test
    fun `never is only claimed when the records reach back to the install`() {
        assertTrue(idle(app(installedDaysAgo = 100))!!.recordsCoverInstall)
        val old = idle(app(installedDaysAgo = 300), recordsFrom = now - 60 * day)!!
        assertFalse(old.recordsCoverInstall)
        assertEquals(60 * day, old.idleMillis)
    }

    @Test
    fun `opened only when installed counts as tried once`() {
        assertEquals(Idleness.TRIED_ONCE, idle(app(installedDaysAgo = 80, openedDaysAgo = 79))?.kind)
    }

    @Test
    fun `usage from before a reinstall is ignored`() {
        assertEquals(Idleness.NEVER_OPENED, idle(app(installedDaysAgo = 50, openedDaysAgo = 200))?.kind)
    }

    @Test
    fun `months without use is forgotten`() {
        assertEquals(Idleness.FORGOTTEN, idle(app(openedDaysAgo = 120, months = listOf(60 * minute, 0, 0, 0)))?.kind)
        assertNull(idle(app(openedDaysAgo = 60, months = listOf(60 * minute, 0, 0))))
    }

    @Test
    fun `a few minutes in a single month is barely used and needs review`() {
        val app = app(openedDaysAgo = 40, months = listOf(0, 0, 3 * minute, 0))
        assertEquals(Idleness.BARELY_USED, idle(app)?.kind)
        assertEquals(Advice.REVIEW, judge(app).advice)
    }

    @Test
    fun `a plainly forgotten app can go`() {
        assertEquals(Verdict(Advice.REMOVE), judge(app(openedDaysAgo = 200)))
    }

    @Test
    fun `apps that work without being opened are kept`() {
        assertEquals(KeepReason.SYSTEM_ROLE, judge(app().copy(hasSystemRole = true)).keepReason)
        assertEquals(KeepReason.WORKING, judge(app().copy(lastWorked = now - 2 * day)).keepReason)
        assertNull(judge(app().copy(lastWorked = now - 60 * day)).keepReason)
    }

    @Test
    fun `hard to replace apps need review`() {
        val app = app(openedDaysAgo = 200)
        assertEquals(listOf(Caution.NOT_FROM_STORE), judge(app.copy(fromStore = false)).cautions)
        assertEquals(listOf(Caution.HOLDS_DATA), judge(app, dataBytes = 900_000_000).cautions)
        assertEquals(Advice.REVIEW, judge(app, dataBytes = 900_000_000).advice)
        assertEquals(Advice.REMOVE, judge(app.copy(isGame = true), dataBytes = 900_000_000).advice)
    }

    @Test
    fun `a break no longer than an earlier one is a habit, not a goodbye`() {
        assertTrue(UnusedRules.comesBack(listOf(5, 0, 0, 0, 5, 0, 0, 0)))
        assertFalse(UnusedRules.comesBack(listOf(5, 0, 5, 0, 0, 0)))
        assertFalse(UnusedRules.comesBack(listOf(5, 5, 5, 0, 0, 0)))
        assertFalse(UnusedRules.comesBack(listOf(0, 0, 0)))
    }

    @Test
    fun `longer unused and larger apps come first`() {
        val short = Idle(Idleness.FORGOTTEN, 90 * day, true)
        val long = Idle(Idleness.FORGOTTEN, 360 * day, true)
        assertTrue(UnusedRules.priority(long, 100, 0) > UnusedRules.priority(short, 100, 0))
        assertTrue(UnusedRules.priority(short, 900_000_000, 0) > UnusedRules.priority(short, 1_000_000, 0))
    }

    @Test
    fun `purposes are recognised from names`() {
        fun of(label: String, pkg: String = "com.example.app", game: Boolean = false) = AppPurpose.of(label, pkg, game)
        assertEquals(AppPurpose.SIGN_IN, of("Google Authenticator"))
        assertEquals(AppPurpose.MONEY, of("HDFC Bank"))
        assertEquals(AppPurpose.MONEY, of("GPay"))
        assertEquals(AppPurpose.OFFICIAL, of("mAadhaar", "in.gov.uidai.maadhaar"))
        assertEquals(AppPurpose.TOOL, of("Device Info"))
        assertNotNull(of("Universal TV Remote"))
        assertNull(of("Bank Heist", game = true))
        assertNull(of("Instagram"))
        assertNull(of("Payback Stories"))
    }
}
