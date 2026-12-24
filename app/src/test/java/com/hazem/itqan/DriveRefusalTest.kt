package com.hazem.itqan

import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.Status
import com.hazem.itqan.drive.DriveBackup
import org.junit.Assert.assertEquals
import org.junit.Test

/** Which failures of a sign-in are Google's refusal, told apart from the reader's no and from a bad connection. */
class DriveRefusalTest {
    private fun of(code: Int) = DriveBackup.refusal(ApiException(Status(code)))

    @Test fun onlyGooglesRefusalHasACode() {
        assertEquals(10, of(CommonStatusCodes.DEVELOPER_ERROR))
        assertEquals(8, of(CommonStatusCodes.INTERNAL_ERROR))
        for (c in listOf(CommonStatusCodes.CANCELED, CommonStatusCodes.NETWORK_ERROR, CommonStatusCodes.TIMEOUT)) assertEquals(null, of(c))
        assertEquals(null, DriveBackup.refusal(java.io.IOException("no connection")))
        assertEquals(null, DriveBackup.refusal(DriveBackup.NotAllowed()))
    }
}
