/*
 * Copyright (c) 2022-present New Relic Corporation. All rights reserved.
 * SPDX-License-Identifier: Apache-2.0
 */

package com.newrelic.newrelic_mobile

import com.newrelic.agent.android.analytics.AnalyticsAttribute
import com.newrelic.agent.android.analytics.AnalyticsControllerImpl
import com.newrelic.agent.android.analytics.AnalyticsEvent
import com.newrelic.agent.android.analytics.CustomEvent
import com.newrelic.agent.android.analytics.EventListener
import com.newrelic.agent.android.analytics.EventManager
import com.newrelic.agent.android.analytics.EventManagerImpl
import com.newrelic.agent.android.analytics.EventTransformAdapter
import com.newrelic.agent.android.analytics.NetworkEventTransformer
import com.newrelic.agent.android.analytics.NetworkRequestErrorEvent
import com.newrelic.agent.android.analytics.NetworkRequestEvent
import com.newrelic.agent.android.harvest.Harvest
import com.newrelic.agent.android.measurement.HttpTransactionMeasurement
import com.newrelic.agent.android.measurement.consumer.HttpTransactionMeasurementConsumer
import com.newrelic.agent.android.sessionReplay.CompositeEventListener
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class NetworkRequestDomainFilterTest {

    private val defaults = RecordingListener()
    private val filter = NetworkRequestDomainFilter(listOf("sahi.com", "Vendor.CO"), defaults)

    @Test
    fun keepsListedDomainsAndTheirSubdomains() {
        assertTrue(filter.onEventAdded(request("sahi.com")))
        assertTrue(filter.onEventAdded(request("apis.sahi.com")))
        assertTrue(filter.onEventAdded(request("apis.uat.sahi.com")))
        assertTrue(filter.onEventAdded(requestError("ind.idv.vendor.co")))
    }

    @Test
    fun matchesDomainsIgnoringCase() {
        assertTrue(filter.onEventAdded(request("APIS.Sahi.Com")))
        assertTrue(filter.onEventAdded(request("vendor.co")))
    }

    @Test
    fun dropsOtherDomains() {
        assertFalse(filter.onEventAdded(request("sdk-03.moengage.com")))
        assertFalse(filter.onEventAdded(requestError("firebaseremoteconfig.googleapis.com")))
        assertFalse(filter.onEventAdded(request("notsahi.com")))
        assertFalse(filter.onEventAdded(request("sahi.com.evil.io")))
    }

    @Test
    fun dropsRequestsWithoutADomain() {
        val dropAll = NetworkRequestDomainFilter(emptyList(), defaults)

        for (listed in listOf(filter, dropAll)) {
            assertFalse(listed.onEventAdded(NetworkRequestEvent(urlOnly())))
            assertFalse(listed.onEventAdded(NetworkRequestErrorEvent(urlOnly())))
        }
    }

    @Test
    fun keepsOtherEventTypes() {
        assertTrue(filter.onEventAdded(CustomEvent("Custom")))
    }

    @Test
    fun onlyKeptEventsReachTheDefaultListener() {
        filter.onEventAdded(request("apis.sahi.com"))
        filter.onEventAdded(request("sdk-03.moengage.com"))

        assertEquals(1, defaults.added)
    }

    @Test
    fun anEmptyListDropsEveryRequest() {
        val dropAll = NetworkRequestDomainFilter(emptyList(), defaults)

        assertFalse(dropAll.onEventAdded(request("apis.sahi.com")))
        assertTrue(dropAll.onEventAdded(CustomEvent("Custom")))
    }

    @Test
    fun delegatesEveryOtherCallback() {
        val event = request("apis.sahi.com")

        assertFalse(filter.onEventOverflow(event))
        assertTrue(filter.onEventEvicted(event))
        filter.onEventQueueSizeExceeded(60)
        filter.onEventQueueTimeExceeded(300)

        assertEquals(listOf("overflow", "evicted", "size:60", "time:300"), defaults.calls)
    }

    @Test
    fun filtersRequestsRestoredFromTheEventStore() {
        assertTrue(filter.onEventAdded(restored(request("apis.sahi.com"))))
        assertFalse(filter.onEventAdded(restored(request("sdk-03.moengage.com"))))
        assertFalse(filter.onEventAdded(restored(requestError("sdk-03.moengage.com"))))
    }

    @Test
    fun installKeepsTheHostListenersVeto() {
        val eventManager = EventManagerImpl()
        val host = RecordingListener(accept = false)
        eventManager.setEventListener(host)

        NetworkRequestDomainFilter.install(listOf("sahi.com"), eventManager)

        assertFalse(eventManager.listener.onEventAdded(request("apis.sahi.com")))
        assertFalse(eventManager.listener.onEventAdded(CustomEvent("Custom")))
        eventManager.listener.onEventFlush()
        assertEquals(listOf("flush"), host.calls)
    }

    @Test
    fun installWithoutAHostListenerDelegatesToTheEventManager() {
        val eventManager = EventManagerImpl()

        NetworkRequestDomainFilter.install(listOf("sahi.com"), eventManager)

        assertSame(eventManager, (eventManager.listener as NetworkRequestDomainFilter).previous)
    }

    @Test
    fun reinstallingReplacesThePluginsFilter() {
        val eventManager = EventManagerImpl()
        val host = RecordingListener()
        eventManager.setEventListener(host)

        NetworkRequestDomainFilter.install(listOf("sahi.com"), eventManager)
        NetworkRequestDomainFilter.install(listOf("vendor.co"), eventManager)

        val filter = eventManager.listener as NetworkRequestDomainFilter
        assertSame(host, filter.previous)
        assertTrue(filter.onEventAdded(request("vendor.co")))
        assertFalse(filter.onEventAdded(request("apis.sahi.com")))
    }

    @Test
    fun installingNullRestoresThePreviousListener() {
        val eventManager = EventManagerImpl()
        val host = RecordingListener()
        eventManager.setEventListener(host)

        NetworkRequestDomainFilter.install(listOf("sahi.com"), eventManager)
        NetworkRequestDomainFilter.install(null, eventManager)

        assertSame(host, eventManager.listener)
    }

    @Test
    fun installingNullWithoutAHostListenerRestoresTheEventManager() {
        val eventManager = EventManagerImpl()

        NetworkRequestDomainFilter.install(listOf("sahi.com"), eventManager)
        NetworkRequestDomainFilter.install(null, eventManager)

        assertSame(eventManager, eventManager.listener)
    }

    @Test
    fun installFiltersInsideSessionReplaysListener() {
        val eventManager = EventManagerImpl()
        val host = RecordingListener()
        val composite = CompositeEventListener(RecordingListener())
        composite.setUserListener(host)
        eventManager.setEventListener(composite)

        NetworkRequestDomainFilter.install(listOf("sahi.com"), eventManager)

        assertSame(composite, eventManager.listener)
        assertSame(host, (composite.userListener as NetworkRequestDomainFilter).previous)
        assertFalse(composite.onEventAdded(request("sdk-03.moengage.com")))

        NetworkRequestDomainFilter.install(null, eventManager)

        assertSame(host, composite.userListener)
    }

    @Test
    fun installingNullInsideSessionReplayClearsAnAddedUserListener() {
        val eventManager = EventManagerImpl()
        val composite = CompositeEventListener(RecordingListener())
        eventManager.setEventListener(composite)

        NetworkRequestDomainFilter.install(listOf("sahi.com"), eventManager)
        NetworkRequestDomainFilter.install(null, eventManager)

        assertNull(composite.userListener)
    }

    @Test
    fun keepsTheHostsRedactionOfTransactionUrls() {
        val redact = NetworkEventTransformer(mapOf("/orders/\\d+" to "/orders/redacted"))

        assertEquals("https://apis.sahi.com/orders/redacted", bufferedUrlBehind(redact))
    }

    @Test
    fun keepsTheHostsRemovalOfTransactionUrls() {
        val remove = object : EventTransformAdapter() {
            override fun onAttributeTransform(attributeName: String?, attributeValue: String?): String? = null
        }

        assertNull(bufferedUrlBehind(remove))
    }

    @Test
    fun leavesTransactionUrlsAloneWithoutAHostAdapter() {
        assertEquals("https://apis.sahi.com/orders/1", filter.onAttributeTransform(AnalyticsAttribute.REQUEST_URL_ATTRIBUTE, "https://apis.sahi.com/orders/1"))
    }

    private fun bufferedUrlBehind(host: EventListener): String? {
        val eventManager = AnalyticsControllerImpl.getInstance().eventManager as EventManagerImpl
        eventManager.setEventListener(host)
        NetworkRequestDomainFilter.install(listOf("sahi.com"), eventManager)
        Harvest.setInstance(Harvest())
        Harvest.getInstance().createHarvester()

        try {
            HttpTransactionMeasurementConsumer().consumeMeasurement(
                HttpTransactionMeasurement("https://apis.sahi.com/orders/12345", "GET", 200, 0, 0, 1.0, 0, 0, null)
            )
            return Harvest.getInstance().harvestData.httpTransactions.httpTransactions.single().url
        } finally {
            eventManager.setEventListener(null)
            Harvest.setInstance(Harvest())
        }
    }

    private fun urlOnly() =
        mutableSetOf(AnalyticsAttribute(AnalyticsAttribute.REQUEST_URL_ATTRIBUTE, "not a url"))

    private fun restored(event: AnalyticsEvent) =
        AnalyticsEvent.eventFromJsonString(event.eventUUID, event.asJsonObject().toString())

    private fun request(domain: String) = NetworkRequestEvent(domainAttribute(domain))

    private fun requestError(domain: String) = NetworkRequestErrorEvent(domainAttribute(domain))

    private fun domainAttribute(domain: String) =
        mutableSetOf(AnalyticsAttribute(AnalyticsAttribute.REQUEST_DOMAIN_ATTRIBUTE, domain))

    private class RecordingListener(private val accept: Boolean = true) : EventListener {
        var added = 0
        val calls = mutableListOf<String>()

        override fun onEventAdded(event: AnalyticsEvent): Boolean {
            added++
            return accept
        }

        override fun onEventOverflow(event: AnalyticsEvent): Boolean {
            calls += "overflow"
            return false
        }

        override fun onEventEvicted(event: AnalyticsEvent): Boolean {
            calls += "evicted"
            return true
        }

        override fun onEventQueueSizeExceeded(currentQueueSize: Int) {
            calls += "size:$currentQueueSize"
        }

        override fun onEventQueueTimeExceeded(maxBufferTimeInSec: Int) {
            calls += "time:$maxBufferTimeInSec"
        }

        override fun onEventFlush() {
            calls += "flush"
        }

        override fun onStart(eventManager: EventManager) {}

        override fun onShutdown() {}
    }
}
