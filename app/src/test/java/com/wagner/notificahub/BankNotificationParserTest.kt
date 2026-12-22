package com.wagner.notificahub

import com.wagner.notificahub.notification.BankNotificationParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BankNotificationParserTest {

    @Test
    fun `compra nubank com valor e estabelecimento`() {
        val parsed = BankNotificationParser.parse(
            "com.nu.production",
            "Compra aprovada",
            "Compra de R$ 45,90 aprovada no iFood no cartão com final 1234."
        )
        assertNotNull(parsed)
        assertEquals("Nubank", parsed!!.bankName)
        assertEquals(45.90, parsed.amount, 0.001)
        assertEquals("1234", parsed.cardLastDigits)
        assertTrue(parsed.isExpense)
    }

    @Test
    fun `pix recebido nao e despesa`() {
        val parsed = BankNotificationParser.parse(
            "com.nu.production",
            "Pix recebido",
            "Você recebeu um pix de R$ 250,00 de Maria Silva."
        )
        assertNotNull(parsed)
        assertEquals(250.00, parsed!!.amount, 0.001)
        assertFalse(parsed.isExpense)
    }

    @Test
    fun `valor com milhar`() {
        val parsed = BankNotificationParser.parse(
            "br.com.neon",
            "Compra aprovada",
            "Compra de R$ 1.250,00 aprovada no Mercado Livre."
        )
        assertNotNull(parsed)
        assertEquals(1250.00, parsed!!.amount, 0.001)
        assertEquals("Neon", parsed.bankName)
    }

    @Test
    fun `app financeiro conhecido e promocao ignorada pelo servico`() {
        assertTrue(BankNotificationParser.isFinancialApp("com.picpay", "PicPay", "Compra aprovada"))
        assertFalse(
            BankNotificationParser.isFinancialApp(
                "com.exemplo.jogo", "Novo nível", "Você ganhou uma estrela"
            )
        )
    }
}
