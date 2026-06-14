package com.example.wallet.domain

import com.example.wallet.exception.InsufficientBalanceException
import jakarta.persistence.*
import java.math.BigDecimal
import java.time.LocalDateTime

@Entity
@Table(name = "wallets")
class Wallet(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long = 0,

    @Column(nullable = false, unique = true)
    val userId: String,

    @Column(nullable = false)
    var balance: BigDecimal,

    @Column(nullable = false, length = 3)
    val currency: String,

    @Column(nullable = false)
    val createdAt: LocalDateTime = LocalDateTime.now(),

    @Column(nullable = false)
    var updatedAt: LocalDateTime = LocalDateTime.now()
) {
    fun deposit(amount: BigDecimal) {
        require(amount > BigDecimal.ZERO) { "Deposit amount must be positive" }
        this.balance = this.balance.add(amount)
        this.updatedAt = LocalDateTime.now()
    }

    fun withdraw(amount: BigDecimal) {
        require(amount > BigDecimal.ZERO) { "Withdrawal amount must be positive" }
        if (this.balance < amount) {
            throw InsufficientBalanceException("Wallet $id has insufficient balance. Required: $amount, Available: $balance")
        }
        this.balance = this.balance.subtract(amount)
        this.updatedAt = LocalDateTime.now()
    }
}
