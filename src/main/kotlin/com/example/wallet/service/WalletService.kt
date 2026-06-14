package com.example.wallet.service

import com.example.wallet.domain.EntryType
import com.example.wallet.domain.LedgerEntry
import com.example.wallet.domain.Wallet
import com.example.wallet.exception.CurrencyMismatchException
import com.example.wallet.exception.InvalidAmountException
import com.example.wallet.exception.WalletNotFoundException
import com.example.wallet.repository.LedgerEntryRepository
import com.example.wallet.repository.WalletRepository
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.math.BigDecimal
import java.time.LocalDateTime
import java.util.UUID

@Service
class WalletService(
    private val walletRepository: WalletRepository,
    private val ledgerEntryRepository: LedgerEntryRepository
) {
    private val logger = LoggerFactory.getLogger(WalletService::class.java)

    @Transactional
    fun createWallet(userId: String, currency: String, initialBalance: BigDecimal): Wallet {
        if (initialBalance < BigDecimal.ZERO) {
            throw InvalidAmountException("Initial balance cannot be negative")
        }
        logger.info("Creating wallet for user $userId with currency $currency and balance $initialBalance")
        val wallet = Wallet(
            userId = userId,
            balance = BigDecimal.ZERO, // Starts at zero, then we deposit to create ledger entries
            currency = currency.uppercase()
        )
        val savedWallet = walletRepository.save(wallet)

        if (initialBalance > BigDecimal.ZERO) {
            // Log ledger entry for the initial deposit
            val txId = UUID.randomUUID()
            savedWallet.deposit(initialBalance)
            walletRepository.save(savedWallet)
            
            ledgerEntryRepository.save(
                LedgerEntry(
                    transactionId = txId,
                    walletId = savedWallet.id,
                    amount = initialBalance,
                    entryType = EntryType.CREDIT,
                    description = "Initial Deposit"
                )
            )
        }
        return savedWallet
    }

    @Transactional(readOnly = true)
    fun getWallet(id: Long): Wallet {
        return walletRepository.findById(id).orElseThrow {
            WalletNotFoundException("Wallet $id not found")
        }
    }

    @Transactional(readOnly = true)
    fun getWalletByUserId(userId: String): Wallet {
        return walletRepository.findByUserId(userId).orElseThrow {
            WalletNotFoundException("Wallet for user $userId not found")
        }
    }

    @Transactional
    fun deposit(walletId: Long, amount: BigDecimal, description: String): Wallet {
        if (amount <= BigDecimal.ZERO) {
            throw InvalidAmountException("Deposit amount must be positive")
        }
        
        // Lock the wallet to prevent concurrent update anomalies
        val wallet = walletRepository.findByIdForUpdate(walletId).orElseThrow {
            WalletNotFoundException("Wallet $walletId not found")
        }
        
        wallet.deposit(amount)
        val savedWallet = walletRepository.save(wallet)

        ledgerEntryRepository.save(
            LedgerEntry(
                transactionId = UUID.randomUUID(),
                walletId = walletId,
                amount = amount,
                entryType = EntryType.CREDIT,
                description = description
            )
        )
        return savedWallet
    }

    @Transactional
    fun withdraw(walletId: Long, amount: BigDecimal, description: String): Wallet {
        if (amount <= BigDecimal.ZERO) {
            throw InvalidAmountException("Withdrawal amount must be positive")
        }

        // Lock the wallet to prevent concurrent update anomalies
        val wallet = walletRepository.findByIdForUpdate(walletId).orElseThrow {
            WalletNotFoundException("Wallet $walletId not found")
        }

        wallet.withdraw(amount)
        val savedWallet = walletRepository.save(wallet)

        ledgerEntryRepository.save(
            LedgerEntry(
                transactionId = UUID.randomUUID(),
                walletId = walletId,
                amount = amount.negate(),
                entryType = EntryType.DEBIT,
                description = description
            )
        )
        return savedWallet
    }

    @Transactional
    fun transfer(fromWalletId: Long, toWalletId: Long, amount: BigDecimal, description: String): TransferResult {
        if (amount <= BigDecimal.ZERO) {
            throw InvalidAmountException("Transfer amount must be positive")
        }
        if (fromWalletId == toWalletId) {
            throw InvalidAmountException("Cannot transfer to the same wallet")
        }

        logger.info("Initiating transfer of $amount from wallet $fromWalletId to wallet $toWalletId")

        // 1. Deadlock Prevention: Lock wallets in ascending order of their IDs
        val firstId = minOf(fromWalletId, toWalletId)
        val secondId = maxOf(fromWalletId, toWalletId)

        val firstWallet = walletRepository.findByIdForUpdate(firstId).orElseThrow {
            WalletNotFoundException("Wallet $firstId not found")
        }
        val secondWallet = walletRepository.findByIdForUpdate(secondId).orElseThrow {
            WalletNotFoundException("Wallet $secondId not found")
        }

        val fromWallet = if (fromWalletId == firstId) firstWallet else secondWallet
        val toWallet = if (toWalletId == firstId) firstWallet else secondWallet

        // 2. Validate Currencies match
        if (fromWallet.currency != toWallet.currency) {
            throw CurrencyMismatchException(
                "Currency mismatch: from wallet uses ${fromWallet.currency}, to wallet uses ${toWallet.currency}"
            )
        }

        // 3. Perform transfer logic (withdraw checks balance internally)
        fromWallet.withdraw(amount)
        toWallet.deposit(amount)

        // 4. Save updated wallet states
        walletRepository.save(fromWallet)
        walletRepository.save(toWallet)

        // 5. Generate matching double-entry ledger entries
        val txId = UUID.randomUUID()
        
        val debitEntry = ledgerEntryRepository.save(
            LedgerEntry(
                transactionId = txId,
                walletId = fromWalletId,
                amount = amount.negate(),
                entryType = EntryType.DEBIT,
                description = "Transfer to Wallet $toWalletId: $description"
            )
        )

        val creditEntry = ledgerEntryRepository.save(
            LedgerEntry(
                transactionId = txId,
                walletId = toWalletId,
                amount = amount,
                entryType = EntryType.CREDIT,
                description = "Transfer from Wallet $fromWalletId: $description"
            )
        )

        return TransferResult(
            transactionId = txId,
            fromWalletId = fromWalletId,
            toWalletId = toWalletId,
            amount = amount,
            currency = fromWallet.currency,
            timestamp = debitEntry.createdAt
        )
    }

    @Transactional(readOnly = true)
    fun getStatement(walletId: Long): List<LedgerEntry> {
        // Ensure wallet exists
        if (!walletRepository.existsById(walletId)) {
            throw WalletNotFoundException("Wallet $walletId not found")
        }
        return ledgerEntryRepository.findAllByWalletIdOrderByCreatedAtDesc(walletId)
    }

    @Transactional(readOnly = true)
    fun auditWallet(walletId: Long): AuditResult {
        val wallet = walletRepository.findById(walletId).orElseThrow {
            WalletNotFoundException("Wallet $walletId not found")
        }
        val ledgerSum = ledgerEntryRepository.sumAmountByWalletId(walletId) ?: BigDecimal.ZERO
        val matches = wallet.balance.compareTo(ledgerSum) == 0
        return AuditResult(
            walletId = walletId,
            walletBalance = wallet.balance,
            ledgerSum = ledgerSum,
            integrityMatches = matches
        )
    }
}

data class TransferResult(
    val transactionId: UUID,
    val fromWalletId: Long,
    val toWalletId: Long,
    val amount: BigDecimal,
    val currency: String,
    val timestamp: LocalDateTime
)

data class AuditResult(
    val walletId: Long,
    val walletBalance: BigDecimal,
    val ledgerSum: BigDecimal,
    val integrityMatches: Boolean
)
