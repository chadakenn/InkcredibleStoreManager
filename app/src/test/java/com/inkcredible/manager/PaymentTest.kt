package com.inkcredible.manager

import org.json.JSONObject
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PaymentTest {
    @Test fun sessionReferenceAloneDoesNotConfirmPayment() {
        assertFalse(isPaid(JSONObject().put("stripeSessionId", "fixture")))
    }

    @Test fun explicitUnpaidIsNotOverriddenBySessionId() {
        assertFalse(isPaid(JSONObject().put("paid", false).put("stripeSessionId", "fixture")))
    }

    @Test fun confirmedOrdersCountWithOrWithoutStripe() {
        val paid = JSONObject().put("paid", true)
        assertTrue(isPaid(paid))
        assertTrue(isPaid(paid.put("stripeSessionId", "fixture")))
    }
}
