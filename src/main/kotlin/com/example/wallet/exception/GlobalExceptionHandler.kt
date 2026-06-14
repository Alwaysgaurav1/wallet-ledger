package com.example.wallet.exception

import org.slf4j.LoggerFactory
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice
import java.time.LocalDateTime

@RestControllerAdvice
class GlobalExceptionHandler {
    private val logger = LoggerFactory.getLogger(GlobalExceptionHandler::class.java)

    @ExceptionHandler(WalletNotFoundException::class)
    fun handleWalletNotFound(ex: WalletNotFoundException): ResponseEntity<ErrorResponse> {
        return buildResponse(ex.message ?: "Wallet not found", HttpStatus.NOT_FOUND)
    }

    @ExceptionHandler(InsufficientBalanceException::class)
    fun handleInsufficientBalance(ex: InsufficientBalanceException): ResponseEntity<ErrorResponse> {
        return buildResponse(ex.message ?: "Insufficient balance", HttpStatus.UNPROCESSABLE_ENTITY)
    }

    @ExceptionHandler(CurrencyMismatchException::class)
    fun handleCurrencyMismatch(ex: CurrencyMismatchException): ResponseEntity<ErrorResponse> {
        return buildResponse(ex.message ?: "Currency mismatch", HttpStatus.BAD_REQUEST)
    }

    @ExceptionHandler(InvalidAmountException::class)
    fun handleInvalidAmount(ex: InvalidAmountException): ResponseEntity<ErrorResponse> {
        return buildResponse(ex.message ?: "Invalid amount", HttpStatus.BAD_REQUEST)
    }

    @ExceptionHandler(DuplicateRequestException::class)
    fun handleDuplicateRequest(ex: DuplicateRequestException): ResponseEntity<ErrorResponse> {
        return buildResponse(ex.message ?: "Duplicate request key", HttpStatus.CONFLICT)
    }

    @ExceptionHandler(IllegalArgumentException::class)
    fun handleIllegalArgument(ex: IllegalArgumentException): ResponseEntity<ErrorResponse> {
        return buildResponse(ex.message ?: "Invalid request argument", HttpStatus.BAD_REQUEST)
    }

    @ExceptionHandler(Exception::class)
    fun handleGeneralException(ex: Exception): ResponseEntity<ErrorResponse> {
        logger.error("Unexpected error occurred", ex)
        return buildResponse("An unexpected error occurred", HttpStatus.INTERNAL_SERVER_ERROR)
    }

    private fun buildResponse(message: String, status: HttpStatus): ResponseEntity<ErrorResponse> {
        val body = ErrorResponse(
            status = status.value(),
            error = status.reasonPhrase,
            message = message,
            timestamp = LocalDateTime.now()
        )
        return ResponseEntity(body, status)
    }
}

data class ErrorResponse(
    val status: Int,
    val error: String,
    val message: String,
    val timestamp: LocalDateTime
)
