/*
 * Copyright (c) 2022-present New Relic Corporation. All rights reserved.
 * SPDX-License-Identifier: Apache-2.0
 */

package com.newrelic.newrelic_mobile

import com.newrelic.agent.android.analytics.AnalyticsAttribute
import com.newrelic.agent.android.analytics.AnalyticsEvent
import com.newrelic.agent.android.analytics.CustomEvent
import com.newrelic.agent.android.analytics.EventListener
import com.newrelic.agent.android.analytics.EventManager
import com.newrelic.agent.android.analytics.NetworkRequestErrorEvent
import com.newrelic.agent.android.analytics.NetworkRequestEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
    fun keepsNetworkEventsWithoutADomain() {
        assertTrue(filter.onEventAdded(NetworkRequestEvent(mutableSetOf())))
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

    private fun request(domain: String) = NetworkRequestEvent(domainAttribute(domain))

    private fun requestError(domain: String) = NetworkRequestErrorEvent(domainAttribute(domain))

    private fun domainAttribute(domain: String) =
        mutableSetOf(AnalyticsAttribute(AnalyticsAttribute.REQUEST_DOMAIN_ATTRIBUTE, domain))

    private class RecordingListener : EventListener {
        var added = 0
        val calls = mutableListOf<String>()

        override fun onEventAdded(event: AnalyticsEvent): Boolean {
            added++
            return true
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

        override fun onEventFlush() {}

        override fun onStart(eventManager: EventManager) {}

        override fun onShutdown() {}
    }
}
