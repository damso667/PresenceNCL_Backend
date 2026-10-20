package com.example.presencencl_backend.service;

import com.example.presencencl_backend.dto.rapport.RapportFichier;
import com.example.presencencl_backend.dto.rapport.RapportPresenceData;
import com.example.presencencl_backend.dto.presence.PresenceJourResponse;
import com.example.presencencl_backend.enumerate.StatutPresenceJournee;
import com.example.presencencl_backend.enumerate.CodeErreur;
import com.example.presencencl_backend.exception.ApiException;
import lombok.RequiredArgsConstructor;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.poi.xwpf.usermodel.*;
import org.apache.poi.wp.usermodel.HeaderFooterType;
import org.apache.poi.xwpf.usermodel.TableRowAlign;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.*;
import org.springframework.stereotype.Service;
import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigInteger;
import java.text.Normalizer;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Génération des rapports PDF et DOCX avec une mise en page imprimable et homogène. */
@Service @RequiredArgsConstructor
public class ExportRapportService {
    private static final String MIME_PDF = "application/pdf";
    private static final String MIME_DOCX = "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
    private static final Color NAVY = new Color(24, 48, 82);
    private static final Color BLUE = new Color(39, 91, 143);
    private static final Color TEAL = new Color(0, 128, 128);
    private static final Color PALE = new Color(239, 244, 249);
    private static final Color LINE = new Color(211, 220, 230);
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter HEURE = DateTimeFormatter.ofPattern("HH:mm");
    private static final PDType1Font PDF_HELVETICA = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
    private static final PDType1Font PDF_HELVETICA_BOLD = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
    private static final String[] ENTETES = {"Date", "Employé", "Situation", "Arrivée", "Départ", "Retard", "Écart départ", "Présence", "Observation"};
    private static final float[] LARGEURS = {48, 120, 108, 54, 54, 55, 55, 58, 226};

    public RapportFichier exporter(RapportPresenceData data, String format) {
        String type = format == null ? "PDF" : format.trim().toUpperCase(Locale.ROOT);
        try {
            if (type.equals("PDF")) return new RapportFichier(creerPdf(data), nom(data, "pdf"), MIME_PDF);
            if (type.equals("DOCX") || type.equals("WORD"))
                return new RapportFichier(creerDocx(data), nom(data, "docx"), MIME_DOCX);
        } catch (IOException e) {
            throw new IllegalStateException("La génération du rapport a échoué", e);
        }
        throw new ApiException(CodeErreur.FORMAT_RAPPORT_INVALIDE);
    }

    private byte[] creerPdf(RapportPresenceData data) throws IOException {
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            List<PresenceJourResponse> lignes = data.lignes();
            int index = 0, pageNumber = 1;
            do {
                PDPage page = new PDPage(new PDRectangle(PDRectangle.A4.getHeight(), PDRectangle.A4.getWidth()));
                doc.addPage(page);
                try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                    float width = page.getMediaBox().getWidth();
                    float left = 32, usable = width - 64;
                    float y;
                    if (pageNumber == 1) {
                        rectangle(cs, left, 493, usable, 70, NAVY);
                        texte(cs, "RAPPORT DE PRESENCE", left + 18, 532, 19, blanc(), true);
                        texte(cs, couper(data.entreprise(), 50), left + 18, 512, 10, blanc(), false);
                        texte(cs, "Période : " + data.debut().format(DATE) + " au " + data.fin().format(DATE), left + 18, 497, 9, blanc(), false);
                        float cardGap = 8, cardWidth = (usable - 5 * cardGap) / 6;
                        String[] kpiLabels = {"EMPLOYES", "JOURNEES ATTENDUES", "TAUX PRESENCE", "PRESENTS", "ABSENCES", "RETARDS / INCOMPLETS"};
                        String[] kpiValues = {String.valueOf(data.employes()), String.valueOf(data.journeesAttendues()),
                                String.format(Locale.ROOT, "%.1f%%", data.tauxPresence()), String.valueOf(data.presents()),
                                String.valueOf(data.absents()), data.retards() + " / " + data.pointagesIncomplets()};
                        Color[] kpiColors = {BLUE, BLUE, TEAL, TEAL, new Color(176, 69, 69), BLUE};
                        for (int i = 0; i < kpiLabels.length; i++)
                            indicateur(cs, left + i * (cardWidth + cardGap), 421, cardWidth, kpiLabels[i], kpiValues[i], kpiColors[i]);
                        texte(cs, "Généré le " + data.genereLe().atZone(ZoneId.of(data.fuseauHoraire()))
                                .format(DateTimeFormatter.ofPattern("dd/MM/yyyy à HH:mm")) + " - " + data.fuseauHoraire(),
                                left, 402, 8, new Color(90, 103, 118), false);
                        y = dessinerEnteteTable(cs, left, 379);
                    } else {
                        texte(cs, couper(data.entreprise(), 55) + " | Rapport de présence | "
                                + data.debut().format(DATE) + " - " + data.fin().format(DATE), left, 558, 10, NAVY, true);
                        y = dessinerEnteteTable(cs, left, 535);
                    }
                    int capacite = pageNumber == 1 ? 16 : 23;
                    int limite = Math.min(lignes.size(), index + capacite);
                    for (; index < limite; index++) {
                        dessinerLigne(cs, lignes.get(index), left, y, usable, (index % 2 == 1));
                        y -= 20;
                    }
                    if (lignes.isEmpty()) texte(cs, "Aucune donnée ne correspond aux filtres choisis.", left + 8, y - 19, 10, new Color(90, 103, 118), false);
                    texte(cs, "Document administratif - Usage interne", left, 22, 8, new Color(105, 116, 128), false);
                    texte(cs, "Page " + pageNumber, width - 75, 22, 8, new Color(105, 116, 128), false);
                }
                pageNumber++;
            } while (index < lignes.size());
            doc.save(output);
            return output.toByteArray();
        }
    }

    private float dessinerEnteteTable(PDPageContentStream cs, float left, float top) throws IOException {
        float x = left, h = 23;
        rectangle(cs, left, top - h, sum(LARGEURS), h, BLUE);
        for (int i = 0; i < ENTETES.length; i++) {
            texte(cs, ENTETES[i], x + 4, top - 15, 7.2f, blanc(), true);
            x += LARGEURS[i];
        }
        return top - h;
    }

    private void dessinerLigne(PDPageContentStream cs, PresenceJourResponse row, float left, float top,
                               float width, boolean shade) throws IOException {
        float h = 20;
        rectangle(cs, left, top - h, width, h, shade ? PALE : Color.WHITE);
        cs.setStrokingColor(LINE); cs.setLineWidth(0.35f); cs.moveTo(left, top - h); cs.lineTo(left + width, top - h); cs.stroke();
        String[] values = {row.date().format(DATE), row.prenom() + " " + row.nom(), statut(row.statut()),
                heure(row.heureEntree()), heure(row.heureSortie()), minutesRetard(row), ecartDepart(row),
                duree(row.dureePresenceMinutes()), row.contexte() == null ? "" : row.contexte()};
        float x = left;
        for (int i = 0; i < values.length; i++) {
            Color color = i == 2 ? couleurStatut(row) : new Color(42, 52, 64);
            texte(cs, ajuster(values[i], PDF_HELVETICA, 7.2f, LARGEURS[i] - 8), x + 4, top - 13.5f,
                    7.2f, color, i == 2);
            x += LARGEURS[i];
        }
    }

    private void indicateur(PDPageContentStream cs, float x, float y, float w, String titre, String valeur, Color couleur) throws IOException {
        rectangle(cs, x, y, w, 48, PALE);
        rectangle(cs, x, y, 4, 48, couleur);
        texte(cs, titre, x + 12, y + 30, 7.2f, new Color(86, 99, 114), true);
        texte(cs, valeur, x + 12, y + 10, 16, NAVY, true);
    }

    private static void rectangle(PDPageContentStream cs, float x, float y, float w, float h, Color color) throws IOException {
        cs.setNonStrokingColor(color); cs.addRect(x, y, w, h); cs.fill();
    }
    private static void texte(PDPageContentStream cs, String value, float x, float y, float size, Color color, boolean bold) throws IOException {
        cs.beginText(); cs.setFont(bold ? PDF_HELVETICA_BOLD : PDF_HELVETICA, size);
        cs.setNonStrokingColor(color); cs.newLineAtOffset(x, y); cs.showText(pdfSafe(value)); cs.endText();
    }
    private static String pdfSafe(String value) {
        StringBuilder out = new StringBuilder();
        value.codePoints().forEach(cp -> out.appendCodePoint(cp >= 32 && cp <= 255 ? cp : '?'));
        return out.toString();
    }
    private static String ajuster(String text, PDType1Font font, float size, float max) throws IOException {
        String value = pdfSafe(text == null ? "" : text);
        while (!value.isEmpty() && font.getStringWidth(value) * size / 1000f > max) value = value.substring(0, value.length() - 1);
        if (value.length() < (text == null ? 0 : pdfSafe(text).length()) && value.length() > 3) value = value.substring(0, value.length() - 3) + "...";
        return value;
    }

    private byte[] creerDocx(RapportPresenceData data) throws IOException {
        try (XWPFDocument doc = new XWPFDocument(); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            CTSectPr section = doc.getDocument().getBody().isSetSectPr()
                    ? doc.getDocument().getBody().getSectPr() : doc.getDocument().getBody().addNewSectPr();
            CTPageSz size = section.isSetPgSz() ? section.getPgSz() : section.addNewPgSz();
            size.setW(BigInteger.valueOf(16838)); size.setH(BigInteger.valueOf(11906)); size.setOrient(STPageOrientation.LANDSCAPE);
            CTPageMar margins = section.isSetPgMar() ? section.getPgMar() : section.addNewPgMar();
            margins.setTop(BigInteger.valueOf(680)); margins.setBottom(BigInteger.valueOf(680));
            margins.setLeft(BigInteger.valueOf(680)); margins.setRight(BigInteger.valueOf(680));
            XWPFHeader header = doc.createHeader(HeaderFooterType.DEFAULT);
            XWPFParagraph hp = header.createParagraph(); hp.setAlignment(ParagraphAlignment.RIGHT);
            run(hp, data.entreprise() + "  |  RAPPORT DE PRESENCE", 8, "183052", true);
            XWPFFooter footer = doc.createFooter(HeaderFooterType.DEFAULT);
            XWPFParagraph fp = footer.createParagraph(); fp.setAlignment(ParagraphAlignment.CENTER);
            run(fp, "Document administratif - Usage interne - " + data.fuseauHoraire(), 8, "697480", false);

            XWPFParagraph title = doc.createParagraph(); title.setSpacingBefore(120); title.setSpacingAfter(45);
            run(title, "Rapport de présence", 25, "183052", true);
            XWPFParagraph sub = doc.createParagraph(); sub.setSpacingAfter(150);
            run(sub, "Période du " + data.debut().format(DATE) + " au " + data.fin().format(DATE), 12, "395B7B", false);
            XWPFParagraph generated = doc.createParagraph(); generated.setSpacingAfter(110);
            run(generated, "Généré le " + data.genereLe().atZone(ZoneId.of(data.fuseauHoraire()))
                    .format(DateTimeFormatter.ofPattern("dd/MM/yyyy à HH:mm")) + "  |  Fuseau : " + data.fuseauHoraire(), 9, "697480", false);

            XWPFTable kpi = doc.createTable(1, 6); kpi.setWidth("100%");
            String[][] stats = {{"EMPLOYES", String.valueOf(data.employes())},
                    {"JOURNEES ATTENDUES", String.valueOf(data.journeesAttendues())},
                    {"TAUX PRESENCE", String.format(Locale.ROOT, "%.1f%%", data.tauxPresence())},
                    {"PRESENTS", String.valueOf(data.presents())}, {"ABSENCES", String.valueOf(data.absents())},
                    {"RETARDS / INCOMPLETS", data.retards() + " / " + data.pointagesIncomplets()}};
            for (int i = 0; i < stats.length; i++) {
                XWPFTableCell cell = kpi.getRow(0).getCell(i); cell.setColor(i == 2 ? "008080" : "183052");
                cell.setVerticalAlignment(XWPFTableCell.XWPFVertAlign.CENTER);
                XWPFParagraph p = cell.getParagraphs().get(0); p.setAlignment(ParagraphAlignment.CENTER);
                run(p, stats[i][0], 8, "FFFFFF", true);
                XWPFRun valeur = p.createRun(); valeur.addBreak(); valeur.setFontFamily("Aptos");
                valeur.setFontSize(17); valeur.setColor("FFFFFF"); valeur.setBold(true); valeur.setText(stats[i][1]);
            }
            XWPFParagraph gap = doc.createParagraph(); gap.setSpacingAfter(75);
            XWPFTable table = doc.createTable(1, ENTETES.length); table.setWidth("100%"); table.setTableAlignment(TableRowAlign.CENTER);
            XWPFTableRow headerRow = table.getRow(0); repeatTableHeader(headerRow);
            for (int i = 0; i < ENTETES.length; i++) {
                XWPFTableCell cell = headerRow.getCell(i); cell.setColor("275B8F");
                cell.setVerticalAlignment(XWPFTableCell.XWPFVertAlign.CENTER);
                setCellText(cell, ENTETES[i], 8, "FFFFFF", true, ParagraphAlignment.CENTER);
            }
            for (int r = 0; r < data.lignes().size(); r++) {
                PresenceJourResponse row = data.lignes().get(r);
                XWPFTableRow tr = table.createRow();
                String[] values = {row.date().format(DATE), row.prenom() + " " + row.nom(), statut(row.statut()),
                        heure(row.heureEntree()), heure(row.heureSortie()), minutesRetard(row), ecartDepart(row),
                        duree(row.dureePresenceMinutes()), row.contexte() == null ? "" : row.contexte()};
                for (int i = 0; i < values.length; i++) {
                    XWPFTableCell cell = tr.getCell(i); cell.setColor(r % 2 == 0 ? "EFF4F9" : "FFFFFF");
                    cell.setVerticalAlignment(XWPFTableCell.XWPFVertAlign.CENTER);
                    setCellText(cell, values[i], 7.5, i == 2 ? couleurHex(row) : "2A3440", i == 2, i == 0 || i >= 3 && i <= 7
                            ? ParagraphAlignment.CENTER : ParagraphAlignment.LEFT);
                }
            }
            if (data.lignes().isEmpty()) {
                XWPFParagraph empty = doc.createParagraph(); empty.setSpacingBefore(120);
                run(empty, "Aucune donnée ne correspond aux filtres choisis.", 10, "697480", false);
            }
            doc.write(output);
            return output.toByteArray();
        }
    }

    private static void repeatTableHeader(XWPFTableRow row) {
        CTTrPr properties = row.getCtRow().isSetTrPr() ? row.getCtRow().getTrPr() : row.getCtRow().addNewTrPr();
        CTOnOff repeated = properties.addNewTblHeader(); repeated.setVal(true);
    }
    private static void setCellText(XWPFTableCell cell, String value, double size, String color,
                                    boolean bold, ParagraphAlignment alignment) {
        XWPFParagraph p = cell.getParagraphs().get(0); p.setAlignment(alignment); p.setSpacingAfter(0); p.setSpacingBefore(0);
        run(p, value, size, color, bold);
    }
    private static void run(XWPFParagraph paragraph, String text, double size, String color, boolean bold) {
        XWPFRun run = paragraph.createRun(); run.setFontFamily("Aptos"); run.setFontSize(size);
        run.setColor(color); run.setBold(bold); run.setText(text);
    }

    private static String statut(StatutPresenceJournee statut) {
        return switch (statut) {
            case PRESENT -> "Présent"; case ABSENT -> "Absent"; case EN_COURS -> "En cours";
            case POINTAGE_INCOMPLET -> "À vérifier"; case CONGE -> "Congé";
            case ABSENCE_JUSTIFIEE -> "Absence justifiée"; case CONGE_PARTIEL -> "Congé partiel";
            case ABSENCE_JUSTIFIEE_PARTIELLE -> "Absence justifiée partielle";
            case ABSENCE_PARTIELLE -> "Absence partielle"; case JOUR_FERIE -> "Jour férié";
            case REPOS -> "Repos"; case NON_CONVOQUE -> "Non convoqué"; case AVANT_EMBAUCHE -> "Pas encore en poste";
            case COMPTE_DESACTIVE -> "Compte désactivé";
        };
    }
    private static String couleurHex(PresenceJourResponse row) {
        return switch (row.statut()) {
            case ABSENT, ABSENCE_PARTIELLE -> "A33B3B";
            case POINTAGE_INCOMPLET -> "B26A00";
            case PRESENT -> "147D64";
            default -> "183052";
        };
    }
    private static Color couleurStatut(PresenceJourResponse row) {
        return Color.decode("#" + couleurHex(row));
    }
    private static String minutesRetard(PresenceJourResponse row) {
        return row.evenements().stream().filter(e -> e.type() == com.example.presencencl_backend.enumerate.TypePointage.ENTREE
                && e.statutHoraire() == com.example.presencencl_backend.enumerate.StatutHoraire.EN_RETARD)
                .map(e -> e.ecartMinutes() + " min").findFirst().orElse("-");
    }
    private static String ecartDepart(PresenceJourResponse row) {
        var event = row.evenements().stream().filter(e -> e.type() == com.example.presencencl_backend.enumerate.TypePointage.SORTIE).findFirst().orElse(null);
        if (event == null) return "-";
        if (event.statutHoraire() == com.example.presencencl_backend.enumerate.StatutHoraire.DEPART_ANTICIPE)
            return "-" + event.ecartMinutes() + " min";
        return event.ecartMinutes() == 0 ? "0 min" : "+" + event.ecartMinutes() + " min";
    }
    private static String heure(LocalTime heure) { return heure == null ? "-" : heure.format(HEURE); }
    private static String duree(Long minutes) {
        if (minutes == null) return "-";
        return String.format(Locale.ROOT, "%dh%02d", minutes / 60, minutes % 60);
    }
    private static String couper(String texte, int longueur) { return texte == null ? "PresenceNCL" : texte.length() <= longueur ? texte : texte.substring(0, longueur - 3) + "..."; }
    private static float sum(float[] values) { float total = 0; for (float v : values) total += v; return total; }
    private static Color blanc() { return Color.WHITE; }
    private static String nom(RapportPresenceData data, String extension) {
        return "rapport-presences-" + data.debut() + "-" + data.fin() + "." + extension;
    }
}
