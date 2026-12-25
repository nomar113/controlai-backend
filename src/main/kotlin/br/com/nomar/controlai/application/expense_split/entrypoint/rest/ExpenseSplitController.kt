package br.com.nomar.controlai.application.expense_split.entrypoint.rest

import br.com.nomar.controlai.application.expense_split.entrypoint.rest.response.MonthlySplitSummaryResponse
import br.com.nomar.controlai.domain.expense_split.usecase.GetMonthlySplitUseCase
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.server.ResponseStatusException
import java.time.DateTimeException
import java.time.YearMonth

@RestController
@RequestMapping("/expense-split")
class ExpenseSplitController(private val getMonthlySplitUseCase: GetMonthlySplitUseCase) {

    @GetMapping("/summary")
    fun getSummary(@RequestParam month: String): MonthlySplitSummaryResponse {
        val yearMonth = try {
            YearMonth.parse(month)
        } catch (e: DateTimeException) {
            throw ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid month format. Expected YYYY-MM", e)
        }
        return getMonthlySplitUseCase.execute(yearMonth)
            .map(MonthlySplitSummaryResponse::from)
            .onFailure { if (it is NoSuchElementException) throw ResponseStatusException(HttpStatus.NOT_FOUND, it.message) }
            .getOrThrow()
    }
}
