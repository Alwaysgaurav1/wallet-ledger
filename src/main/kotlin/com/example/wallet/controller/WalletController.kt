package com.example.wallet.controller

import com.example.wallet.domain.LedgerEntry
import com.example.wallet.domain.Wallet
import com.example.wallet.service.AuditResult
import com.example.wallet.service.WalletService
import jakarta.validation.Valid
import jakarta.validation.constraints.DecimalMin
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.Size
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.*
import java.math.BigDecimal

@RestController
@RequestMapping("/api/v1/wallets")
class WalletController(private val walletService: WalletService) {

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    fun createWallet(@Valid @RequestBody request: CreateWalletRequest): Wallet {
        return walletService.createWallet(
            userId = request.userId,
            currency = request.currency,
            initialBalance = request.initialBalance ?: BigDecimal.ZERO
        )
    }

    @GetMapping("/{id}")
    fun getWallet(@PathVariable id: Long): Wallet {
        return walletService.getWallet(id)
    }

    @GetMapping("/user/{userId}")
    fun getWalletByUserId(@PathVariable userId: String): Wallet {
        return walletService.getWalletByUserId(userId)
    }

    @PostMapping("/{id}/deposit")
    fun deposit(
        @PathVariable id: Long,
        @Valid @RequestBody request: AdjustBalanceRequest
    ): Wallet {
        return walletService.deposit(
            walletId = id,
            amount = request.amount,
            description = request.description ?: "Deposit"
        )
    }

    @PostMapping("/{id}/withdraw")
    fun withdraw(
        @PathVariable id: Long,
        @Valid @RequestBody request: AdjustBalanceRequest
    ): Wallet {
        return walletService.withdraw(
            walletId = id,
            amount = request.amount,
            description = request.description ?: "Withdrawal"
        )
    }

    @GetMapping("/{id}/statement")
    fun getStatement(@PathVariable id: Long): List<LedgerEntry> {
        return walletService.getStatement(id)
    }

    @GetMapping("/{id}/audit")
    fun auditWallet(@PathVariable id: Long): AuditResult {
        return walletService.auditWallet(id)
    }
}

data class CreateWalletRequest(
    @field:NotBlank(message = "userId is required")
    val userId: String,

    @field:NotBlank(message = "currency is required")
    @field:Size(min = 3, max = 3, message = "currency must be a 3-character ISO code")
    val currency: String,

    @field:DecimalMin(value = "0.0", inclusive = true, message = "initialBalance cannot be negative")
    val initialBalance: BigDecimal?
)

data class AdjustBalanceRequest(
    @field:NotNull(message = "amount is required")
    @field:DecimalMin(value = "0.01", inclusive = true, message = "amount must be greater than zero")
    val amount: BigDecimal,

    val description: String?
)
