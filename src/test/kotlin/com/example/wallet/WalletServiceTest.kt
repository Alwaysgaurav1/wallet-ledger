package com.example.wallet

import com.example.wallet.exception.CurrencyMismatchException
import com.example.wallet.exception.InsufficientBalanceException
import com.example.wallet.exception.InvalidAmountException
import com.example.wallet.service.WalletService
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.transaction.annotation.Transactional
import java.math.BigDecimal

@SpringBootTest
@Transactional
class WalletServiceTest {

    @Autowired
    lateinit var walletService: WalletService

    @Test
    fun `test create wallet and basic operations`() {
        val wallet = walletService.createWallet("user-1", "USD", BigDecimal("100.00"))
        
        assertNotNull(wallet.id)
        assertEquals("user-1", wallet.userId)
        assertEquals(0, BigDecimal("100.00").compareTo(wallet.balance))
        assertEquals("USD", wallet.currency)

        // Verify initial deposit ledger entry
        val statement = walletService.getStatement(wallet.id)
        assertEquals(1, statement.size)
        assertEquals("Initial Deposit", statement[0].description)
        assertEquals(0, BigDecimal("100.00").compareTo(statement[0].amount))
    }

    @Test
    fun `test deposit and withdraw`() {
        val wallet = walletService.createWallet("user-2", "USD", BigDecimal("100.00"))

        walletService.deposit(wallet.id, BigDecimal("50.00"), "Bonus deposit")
        val updated = walletService.getWallet(wallet.id)
        assertEquals(0, BigDecimal("150.00").compareTo(updated.balance))

        walletService.withdraw(wallet.id, BigDecimal("30.00"), "Purchase")
        val finalState = walletService.getWallet(wallet.id)
        assertEquals(0, BigDecimal("120.00").compareTo(finalState.balance))

        // Verify statement history
        val statement = walletService.getStatement(wallet.id)
        assertEquals(3, statement.size)
        assertEquals("Purchase", statement[0].description)
        assertEquals(0, BigDecimal("-30.00").compareTo(statement[0].amount))
        assertEquals("Bonus deposit", statement[1].description)
        assertEquals(0, BigDecimal("50.00").compareTo(statement[1].amount))
    }

    @Test
    fun `test withdraw insufficient balance throws exception`() {
        val wallet = walletService.createWallet("user-3", "USD", BigDecimal("10.00"))
        
        assertThrows(InsufficientBalanceException::class.java) {
            walletService.withdraw(wallet.id, BigDecimal("15.00"), "Overdraft attempt")
        }
    }

    @Test
    fun `test transfer money and check double-entry`() {
        val w1 = walletService.createWallet("sender", "USD", BigDecimal("100.00"))
        val w2 = walletService.createWallet("receiver", "USD", BigDecimal("50.00"))

        val transfer = walletService.transfer(w1.id, w2.id, BigDecimal("40.00"), "Split bill")

        assertNotNull(transfer.transactionId)
        assertEquals(w1.id, transfer.fromWalletId)
        assertEquals(w2.id, transfer.toWalletId)
        assertEquals(0, BigDecimal("40.00").compareTo(transfer.amount))

        // Check balances
        val senderWallet = walletService.getWallet(w1.id)
        val receiverWallet = walletService.getWallet(w2.id)
        assertEquals(0, BigDecimal("60.00").compareTo(senderWallet.balance))
        assertEquals(0, BigDecimal("90.00").compareTo(receiverWallet.balance))

        // Check statements
        val senderStatement = walletService.getStatement(w1.id)
        assertEquals("Transfer to Wallet ${w2.id}: Split bill", senderStatement[0].description)
        assertEquals(0, BigDecimal("-40.00").compareTo(senderStatement[0].amount))

        val receiverStatement = walletService.getStatement(w2.id)
        assertEquals("Transfer from Wallet ${w1.id}: Split bill", receiverStatement[0].description)
        assertEquals(0, BigDecimal("40.00").compareTo(receiverStatement[0].amount))
        
        // Audit both wallets
        val senderAudit = walletService.auditWallet(w1.id)
        assertTrue(senderAudit.integrityMatches)
        val receiverAudit = walletService.auditWallet(w2.id)
        assertTrue(receiverAudit.integrityMatches)
    }

    @Test
    fun `test currency mismatch throws exception`() {
        val w1 = walletService.createWallet("user-usd", "USD", BigDecimal("100.00"))
        val w2 = walletService.createWallet("user-eur", "EUR", BigDecimal("50.00"))

        assertThrows(CurrencyMismatchException::class.java) {
            walletService.transfer(w1.id, w2.id, BigDecimal("10.00"), "Cross border transfer")
        }
    }

    @Test
    fun `test negative deposit amount throws exception`() {
        val wallet = walletService.createWallet("user-4", "USD", BigDecimal("0.00"))
        
        assertThrows(InvalidAmountException::class.java) {
            walletService.deposit(wallet.id, BigDecimal("-5.00"), "Fraud attempt")
        }
    }
}
