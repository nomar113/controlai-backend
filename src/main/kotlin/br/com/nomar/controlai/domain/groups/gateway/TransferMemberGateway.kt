package br.com.nomar.controlai.domain.groups.gateway

// Moves a user between groups as one operation: clears what references them in the group they
// leave and puts the split rule of the group they join back to equal parts
fun interface TransferMemberGateway {
    fun execute(userId: Long, fromGroupId: Long, toGroupId: Long): Result<Unit>
}
