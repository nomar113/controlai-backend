package br.com.nomar.controlai.domain.expense_split.gateway

// Clears every reference to a user who is leaving: their expenses become shared, their cards go
// back to the defaults and their split share is redistributed.
fun interface ReleaseMemberReferencesGateway {
    // groupId null = every group: an account being purged may have left references in a personal
    // group it abandoned when accepting an invite
    fun execute(groupId: Long?, userId: Long): Result<Unit>
}
