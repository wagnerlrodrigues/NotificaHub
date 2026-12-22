package com.wagner.notificahub

import com.wagner.notificahub.notification.BankNotificationParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BankNotificationParserTest {

    private fun parse(pkg: String, title: String, text: String) =
        BankNotificationParser.parse(pkg, title, text)

    @Test
    fun compraNubank() {
        val p = parse("com.nu.production", "Compra aprovada",
            "Compra de R$ 45,90 aprovada no iFood no cartão com final 1234.")!!
        assertEquals("Nubank", p.bankName)
        assertEquals(45.90, p.amount, 0.001)
        assertEquals("1234", p.cardLastDigits)
        assertTrue(p.isExpense)
        assertTrue(p.merchant.contains("Ifood", ignoreCase = true))
        assertEquals("Alimentação", p.category)
    }

    @Test
    fun pixRecebido() {
        val p = parse("com.nu.production", "Pix recebido",
            "Você recebeu um pix de R$ 250,00 de Maria Silva.")!!
        assertEquals(250.00, p.amount, 0.001)
        assertFalse(p.isExpense)
        assertEquals("Pix recebido", p.transactionType)
        assertEquals("PIX", p.paymentMethod)
        assertTrue(p.merchant.contains("Maria"))
    }

    @Test
    fun pixEnviado() {
        val p = parse("br.com.neon", "Pix enviado",
            "Pix enviado para João Santos no valor de R$ 100,00.")!!
        assertEquals("Neon", p.bankName)
        assertEquals("Pix enviado", p.transactionType)
        assertTrue(p.isExpense)
        assertTrue(p.merchant.contains("Joao") || p.merchant.contains("João"))
    }

    @Test
    fun valorNaoConfundeComSaldo() {
        val p = parse("com.itau", "Compra aprovada",
            "Compra de R$ 80,00 aprovada no Mercado Central. Saldo disponível: R$ 1.500,00.")!!
        assertEquals("Itaú", p.bankName)
        assertEquals(80.00, p.amount, 0.001)
    }

    @Test
    fun valorComMilhar() {
        val p = parse("br.com.neon", "Compra aprovada",
            "Compra de R$ 1.250,00 aprovada no Mercado Livre.")!!
        assertEquals(1250.00, p.amount, 0.001)
        assertEquals("Compras", p.category)
    }

    @Test
    fun compraParceladaCredito() {
        val p = parse("com.c6bank.app", "Compra no crédito",
            "Compra aprovada na Amazon de R$ 300,00 em 3x de R$ 100,00 no cartão de crédito final 5678.")!!
        assertEquals("Compra no crédito", p.transactionType)
        assertEquals("Cartão de Crédito", p.paymentMethod)
        assertEquals("Cartão de crédito", p.accountType)
        assertEquals("5678", p.cardLastDigits)
        assertEquals("3x de R$ 100,00", p.installments)
        assertEquals(300.00, p.amount, 0.001)
    }

    @Test
    fun boletoPago() {
        val p = parse("com.picpay", "Boleto pago",
            "Boleto da Enel pago no valor de R$ 189,90.")!!
        assertEquals("Boleto pago", p.transactionType)
        assertEquals("Boleto", p.paymentMethod)
        assertEquals(189.90, p.amount, 0.001)
        assertEquals("Moradia", p.category)
    }

    @Test
    fun faturaFechada() {
        val p = parse("com.nu.production", "Fatura fechada",
            "Sua fatura do Nubank fechou em R$ 1.118,58 e vence em 10/01.")!!
        assertEquals("Fatura fechada", p.transactionType)
        assertEquals(1118.58, p.amount, 0.001)
        assertEquals("Fatura de Cartão", p.paymentMethod)
    }

    @Test
    fun salarioCreditado() {
        val p = parse("br.com.bb.android", "Salário creditado",
            "Salário de R$ 3.500,00 creditado na sua conta corrente.")!!
        assertEquals("Banco do Brasil", p.bankName)
        assertEquals("Salário", p.transactionType)
        assertFalse(p.isExpense)
        assertEquals("Conta corrente", p.accountType)
        assertEquals("Salário", p.category)
    }

    @Test
    fun estorno() {
        val p = parse("com.mercadopago.wallet", "Estorno",
            "Estorno de R$ 59,90 da compra na Shopee creditado na sua carteira.")!!
        assertEquals("Estorno/Reembolso", p.transactionType)
        assertFalse(p.isExpense)
        assertEquals(59.90, p.amount, 0.001)
    }

    @Test
    fun saque() {
        val p = parse("com.bradesco", "Saque realizado",
            "Saque de R$ 200,00 realizado no caixa eletrônico.")!!
        assertEquals("Saque", p.transactionType)
        assertTrue(p.isExpense)
    }

    @Test
    fun recarga() {
        val p = parse("br.com.recargapay", "Recarga realizada",
            "Recarga de R$ 20,00 realizada para o número final 4321.")!!
        assertEquals("RecargaPay", p.bankName)
        assertEquals("Recarga", p.transactionType)
        assertEquals(20.00, p.amount, 0.001)
    }

    @Test
    fun assinatura() {
        val p = parse("com.nu.production", "Assinatura",
            "Assinatura Netflix de R$ 39,90 cobrada no cartão de crédito.")!!
        assertEquals("Assinatura/Recorrência", p.transactionType)
        assertEquals("Lazer", p.category)
    }

    @Test
    fun tedRecebida() {
        val p = parse("com.santander.app", "TED recebida",
            "TED recebida de Empresa XYZ no valor de R$ 2.000,00.")!!
        assertFalse(p.isExpense)
        assertEquals(2000.00, p.amount, 0.001)
    }

    @Test
    fun bancoPeloTexto() {
        val p = parse("com.exemplo.app", "Nubank",
            "Compra aprovada no Posto Shell de R$ 150,00 no débito.")!!
        assertEquals("Nubank", p.bankName)
        assertEquals("Compra no débito", p.transactionType)
        assertEquals("Transporte", p.category)
    }

    @Test
    fun transacionalSemValor() {
        val p = parse("com.nu.production", "Compra detectada",
            "Compra aprovada no seu cartão Nubank.")
        assertNotNull(p)
        assertEquals(0.0, p!!.amount, 0.001)
    }

    @Test
    fun promocaoIgnorada() {
        assertNull(parse("com.nu.production", "Oferta especial",
            "Aproveite 20% de desconto em parceiros selecionados!"))
        assertFalse(BankNotificationParser.isFinancialApp(
            "com.exemplo.jogo", "Novo nível", "Você ganhou uma estrela"))
    }

    @Test
    fun compraRealNubankRocha() {
        val p = parse("com.nu.production", "Compra no crédito aprovada",
            "Compra de R$ 3,60 APROVADA em ROCHA CONTRUCAO para o cartão com final 7377.")!!
        assertEquals("Nubank", p.bankName)
        assertEquals(3.60, p.amount, 0.001)
        assertEquals("Compra no crédito", p.transactionType)
        assertEquals("7377", p.cardLastDigits)
        assertTrue(p.merchant.contains("Rocha"))
        assertFalse(p.merchant.contains("Cartao"))
    }

    @Test
    fun ofertaEmprestimoPreAprovadoIgnorada() {
        // Texto real do Mercado Pago em 22/12/2026: virou "Empréstimo recebido".
        assertNull(parse("com.mercadopago.wallet", "Oportunidade única só para você! 💸",
            "Peça seu empréstimo pré-aprovado e conquiste tudo o que quiser. 😉"))
        assertNull(parse("com.nu.production", "Limite pré-aprovado",
            "Você tem um limite pré-aprovado de R$ 2.000,00. Solicite já!"))
        assertNull(parse("com.picpay", "Cartão para você",
            "Peça já seu cartão de crédito e aproveite os benefícios."))
    }

    @Test
    fun emprestimoRealCreditadoCapturado() {
        val p = parse("com.mercadopago.wallet", "Empréstimo aprovado",
            "Seu empréstimo de R$ 1.500,00 foi aprovado e creditado na sua conta.")!!
        assertEquals("Mercado Pago", p.bankName)
        assertEquals(1500.00, p.amount, 0.001)
        assertEquals("Empréstimo recebido", p.transactionType)
        assertFalse(p.isExpense)
    }

    @Test
    fun appFinanceiroConhecido() {
        assertTrue(BankNotificationParser.isFinancialApp("com.picpay", "PicPay", "Compra aprovada"))
    }
}
