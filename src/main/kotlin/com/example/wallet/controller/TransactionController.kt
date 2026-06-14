package com.example.wallet.controller

import com.example.wallet.service.IdempotencyService
import com.example.wallet.service.RequestResult
import com.example.wallet.service.WalletService
import com.fasterxml.jackson.databind.ObjectMapper
import jakarta.validation.Valid
import jakarta.validation.constraints.DecimalMin
import jakarta.validation.constraints.NotNull
import org.slf4j.LoggerFactory
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.*
import java.math.BigDecimal

@RestController
@RequestMapping("/api/v1/transactions")
class TransactionController(
    private val walletService: WalletService,
    private val idempotencyService: IdempotencyService,
    private val objectMapper: ObjectMapper
) {
    private val logger = LoggerFactory.getLogger(TransactionController::class.java)

    @PostMapping("/transfer")
    fun transfer(
        @RequestHeader("X-Idempotency-Key", required = false) idempotencyKey: String?,
        @Valid @RequestBody request: TransferRequest
    ): ResponseEntity<Any> {
        if (idempotencyKey.isNullOrBlank()) {
            return ResponseEntity.badRequest().body(
                mapOf("error" to "Bad Request", "message" to "X-Idempotency-Key header is required")
            )
        }

        // Check & register request key
        return when (val check = idempotencyService.startRequest(idempotencyKey)) {
            is RequestResult.Completed -> {
                logger.info("Serving cached transfer response for key $idempotencyKey")
                val cachedResult = objectMapper.readValue(check.cachedResponse, Map::class.java)
                
                // If the cached response is an error response (contains "error"), return appropriate status
                val status = if (cachedResult.containsKey("error")) {
                    val statusVal = cachedResult["status"]
                    val intVal = when (statusVal) {
                        is Int -> statusVal
                        is Number -> statusVal.toInt()
                        else -> 500
                    }
                    HttpStatus.valueOf(intVal)
                } else {
                    HttpStatus.OK
                }
                ResponseEntity.status(status).body(cachedResult)
            }
            is RequestResult.New -> {
                try {
                    val result = walletService.transfer(
                        fromWalletId = request.fromWalletId,
                        toWalletId = request.toWalletId,
                        amount = request.amount,
                        description = request.description ?: "Transfer"
                    )
                    val responseJson = objectMapper.writeValueAsString(result)
                    idempotencyService.completeRequest(idempotencyKey, responseJson)
                    ResponseEntity.ok(result)
                } catch (e: Exception) {
                    // Store the error details so a duplicate request gets the identical failure response
                    val status = when (e) {
                        is com.example.wallet.exception.WalletNotFoundException -> HttpStatus.NOT_FOUND
                        is com.example.wallet.exception.InsufficientBalanceException -> HttpStatus.UNPROCESSABLE_ENTITY
                        is com.example.wallet.exception.CurrencyMismatchException,
                        is com.example.wallet.exception.InvalidAmountException,
                        is IllegalArgumentException -> HttpStatus.BAD_REQUEST
                        else -> HttpStatus.INTERNAL_SERVER_ERROR
                    }
                    val errorMap = mapOf(
                        "status" to status.value(),
                        "error" to status.reasonPhrase,
                        "message" to (e.message ?: "Transfer failed"),
                        "timestamp" to java.time.LocalDateTime.now().toString()
                    )
                    val errorJson = objectMapper.writeValueAsString(errorMap)
                    idempotencyService.failRequest(idempotencyKey, errorJson)
                    throw e // Rethrow so GlobalExceptionHandler intercepts and returns it
                }
            }
        }
    }
}

data class TransferRequest(
    @field:NotNull(message = "fromWalletId is required")
    val fromWalletId: Long,

    @field:NotNull(message = "toWalletId is required")
    val toWalletId: Long,

    @field:NotNull(message = "amount is required")
    @field:DecimalMin(value = "0.01", inclusive = true, message = "amount must be positive")
    val amount: BigDecimal,

    val description: String?
)
