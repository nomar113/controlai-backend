package br.com.nomar.controlai.application.expense_split.entrypoint.rest.request

import jakarta.validation.Valid

data class UpdateResponsibleRequest(@field:Valid val responsible: ResponsibleRequest)
