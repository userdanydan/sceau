package be.sceau.desktop

import be.sceau.core.Mention
import be.sceau.core.Placement
import be.sceau.core.SignatureIntent
import be.sceau.core.i18n.Tr
import be.sceau.stamp.PdfFiles
import be.sceau.signing.DemoKey
import be.sceau.signing.PadesVerifier
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.pdmodel.PDPage
import java.io.ByteArrayOutputStream
import java.nio.file.Files

/**
 * `Sceau --self-test` : signe et vérifie un PDF vierge avec la clé de démonstration, sans aucune fenêtre.
 *
 * Pourquoi : l'appli empaquetée tourne sur un runtime Java réduit (voir `modules(...)` dans build.gradle.kts).
 * Un module manquant ne se voit que là, à la première signature ; ce contrôle fait passer toute la chaîne (PDFBox,
 * DSS, CMS, validation, QR) sur ce runtime-là. Code de sortie 0 = OK.
 */
object SelfTest {
    fun run(): Int = runCatching {
        val pdf = PDDocument().use { d -> d.addPage(PDPage()); ByteArrayOutputStream().also { d.save(it) }.toByteArray() }
        val page = PdfFiles.pageSizes(pdf).first()
        val dir = Files.createTempDirectory("sceau-selftest").toFile()
        val workflow = SealWorkflow(SealRegistry(dir.resolve("seals.json")))
        val intent = SignatureIntent(Mention.AGREED_WITH_RESERVATIONS, reservations = "Autotest", reservationType = be.sceau.core.ReservationType.CLAUSE_REFUSAL)
        val out = workflow.sign(
            SealWorkflow.Input("selftest.pdf", pdf, intent, Placement.defaultFor(0, page), null, SealController.DEFAULT_BASE_URL, Tr("fr")),
            DemoKey(),
        )
        val check = PadesVerifier.verify(out.signedPdf).single()
        check(check.intact) { "signature not intact" }
        check(!check.trusted) { "demo certificate must never be presented as recognised" }
        // Le client d'horodatage (DSS + Apache HttpClient) se charge dans le runtime réduit, sans appel réseau :
        // un module Java manquant se verrait ici plutôt qu'à la première signature avec la carte.
        QualifiedTimestamp.source()
        dir.deleteRecursively()
        println("SELF-TEST OK: seal ${out.record.sealId}, ${out.signedPdf.size} bytes, signer ${check.signerName}")
        0
    }.getOrElse { e ->
        System.err.println("SELF-TEST FAILED: $e")
        e.printStackTrace()
        1
    }
}
