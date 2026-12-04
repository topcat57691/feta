package uk.co.feta.widget
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
class ModelTest {
    @Test fun ignoresRunningAndCompletedLoads() {
        val state=JSONObject("""{"flowInstances":[{"id":"a","flowId":"laundry","stateId":"washing"},{"id":"b","flowId":"laundry","stateId":"ready-to-put-away","completedAt":"2026-01-01"}]}""")
        assertNull(Model.job(state))
    }
    @Test fun selectsOldestReadyLoad() {
        val state=JSONObject("""{"flowInstances":[{"id":"a","flowId":"laundry","stateId":"wash-complete","updatedAt":"2026-01-02","name":"Towels"},{"id":"b","flowId":"laundry","stateId":"dryer-complete","updatedAt":"2026-01-01","name":"Clothes"}]}""")
        assertEquals("b",Model.job(state)?.id)
    }
    @Test fun occupiedDryerDoesNotOfferTransfer() {
        assertFalse(Model.actions("wash-complete",true).any { it.second=="transfer-to-dryer" })
        assertTrue(Model.actions("wash-complete",false).any { it.second=="transfer-to-dryer" })
    }
    @Test fun actionTokenChangesWithStateTimestamp() {
        assertNotEquals(Job("x","wet","1","a","b").token,Job("x","wet","2","a","b").token)
    }
}
