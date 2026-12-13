package com.safwat.hr.ui.license;

import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.NodeOrientation;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.scene.text.Text;
import javafx.scene.text.TextFlow;
import javafx.stage.Modality;
import javafx.stage.Screen;
import javafx.stage.Stage;
import javafx.stage.StageStyle;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.stream.Collectors;

/**
 * نافذة اتفاقية الترخيص — تظهر مرة واحدة قبل تسجيل الدخول،
 * أو كلما تغيّر نص الاتفاقية (بتغيّر بصمة SHA-256).
 */
public class LicenseDialog {

    /** نتيجة عرض النافذة: قرار المستخدم + بصمة النص المعروض. */
    public record Result(boolean accepted, String hash) {}

    public static Result showAndWait() {
        String licenseTextStr = loadLicenseText();
        String hash = sha256(licenseTextStr);

        Stage dialog = new Stage();
        dialog.initModality(Modality.APPLICATION_MODAL);
        dialog.initStyle(StageStyle.DECORATED);
        dialog.setTitle("HR Mate - اتفاقية الترخيص");
        dialog.setResizable(true);
        dialog.setMinWidth(520);
        dialog.setMinHeight(400);

        // ── العنوان ──
        Label title = new Label("اتفاقية ترخيص استخدام HR Mate");
        title.setNodeOrientation(NodeOrientation.RIGHT_TO_LEFT);
        title.setStyle("-fx-font-size: 18px; -fx-font-weight: bold; -fx-text-fill: #1e293b;");

        Label hint = new Label("يرجى قراءة الاتفاقية والموافقة عليها قبل استخدام التطبيق:");
        hint.setNodeOrientation(NodeOrientation.RIGHT_TO_LEFT);
        hint.setStyle("-fx-font-size: 13px; -fx-text-fill: #475569;");
        hint.setWrapText(true);

        // ── نص الاتفاقية: TextFlow داخل ScrollPane ──
        Text licenseNode = new Text(licenseTextStr);
        licenseNode.setStyle(
                "-fx-font-family: 'Tajawal', 'Segoe UI', sans-serif;" +
                        "-fx-font-size: 13px;" +
                        "-fx-fill: #1e293b;"
        );
        // قيمة مبدئية كبيرة عشان أول عرض مايقصّش النص قبل ضبط العرض الحقيقي
        licenseNode.setWrappingWidth(600);

        TextFlow textFlow = new TextFlow(licenseNode);
        textFlow.setNodeOrientation(NodeOrientation.RIGHT_TO_LEFT);
        textFlow.setPadding(new Insets(12));
        textFlow.setStyle("-fx-background-color: #f8fafc;");
        textFlow.setMaxWidth(Double.MAX_VALUE);

        ScrollPane scrollPane = new ScrollPane(textFlow);
        scrollPane.setFitToWidth(false);   // نخلي المحتوى ياخد عرضه الطبيعي (wrappingWidth)
        scrollPane.setFitToHeight(false);
        scrollPane.setNodeOrientation(NodeOrientation.RIGHT_TO_LEFT);
        scrollPane.setHbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        scrollPane.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        scrollPane.setStyle("-fx-border-color: #cbd5e1; -fx-background-color: #f8fafc;");
        VBox.setVgrow(scrollPane, Priority.ALWAYS);

        // ضبط عرض النص لما الـ viewport يتحدد
        scrollPane.viewportBoundsProperty().addListener((obs, old, nv) -> {
            double w = nv.getWidth() - 24; // 24 = padding الجانبين
            if (w > 0) licenseNode.setWrappingWidth(w);
        });

        // ضبط أولي بعد أول layout
        scrollPane.layoutBoundsProperty().addListener((obs, old, nv) -> {
            double w = scrollPane.getViewportBounds().getWidth() - 24;
            if (w > 0) licenseNode.setWrappingWidth(w);
        });

        // ── الأزرار ──
        Button btnDecline = new Button("رفض");
        btnDecline.setStyle(
                "-fx-background-color: transparent;" +
                        "-fx-border-color: #dc2626;" +
                        "-fx-text-fill: #dc2626;" +
                        "-fx-border-radius: 6;" +
                        "-fx-background-radius: 6;" +
                        "-fx-padding: 8 20;" +
                        "-fx-cursor: hand;"
        );

        Button btnAgree = new Button("أوافق وأتابع");
        btnAgree.setStyle(
                "-fx-background-color: #2563eb;" +
                        "-fx-text-fill: white;" +
                        "-fx-border-radius: 6;" +
                        "-fx-background-radius: 6;" +
                        "-fx-padding: 8 20;" +
                        "-fx-cursor: hand;" +
                        "-fx-font-weight: bold;"
        );
        btnAgree.setDefaultButton(true);

        boolean[] accepted = {false};

        btnAgree.setOnAction(e -> {
            accepted[0] = true;
            dialog.close();
        });

        btnDecline.setOnAction(e -> {
            accepted[0] = false;
            dialog.close();
        });

        dialog.setOnCloseRequest(e -> accepted[0] = false);

        HBox buttonBar = new HBox(12, btnDecline, btnAgree);
        buttonBar.setAlignment(Pos.CENTER_LEFT);
        buttonBar.setPadding(new Insets(10, 0, 0, 0));

        VBox root = new VBox(12, title, hint, scrollPane, buttonBar);
        root.setNodeOrientation(NodeOrientation.RIGHT_TO_LEFT);
        root.setPadding(new Insets(24));
        root.setStyle(
                "-fx-background-color: white;" +
                        "-fx-border-color: #cbd5e1;" +
                        "-fx-border-width: 1;"
        );

        dialog.setScene(new Scene(root, 680, 520));

        dialog.setOnShown(e -> {
            var vb = Screen.getPrimary().getVisualBounds();
            dialog.setX((vb.getWidth() - dialog.getWidth()) / 2);
            dialog.setY((vb.getHeight() - dialog.getHeight()) / 2);

            // ضبط عرض النص بعد ما الـ viewport يتحسب فعلاً
            Platform.runLater(() -> {
                double w = scrollPane.getViewportBounds().getWidth() - 24;
                if (w > 0) licenseNode.setWrappingWidth(w);
            });
        });

        dialog.showAndWait();
        return new Result(accepted[0], hash);
    }

    /** النص الخام للاتفاقية (للتحقق من البصمة قبل العرض). */
    public static String rawText() {
        return loadLicenseText();
    }

    /** تحميل نص الاتفاقية من resources/com/safwat/hr/license.txt بترميز UTF-8. */
    private static String loadLicenseText() {
        try (InputStream is = LicenseDialog.class.getResourceAsStream("/com/safwat/hr/license.txt")) {
            if (is == null) {
                return "تعذر العثور على ملف الاتفاقية (license.txt).";
            }
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(is, StandardCharsets.UTF_8))) {
                return reader.lines().collect(Collectors.joining("\n"));
            }
        } catch (Exception e) {
            return "تعذر تحميل الاتفاقية: " + e.getMessage();
        }
    }

    /** SHA-256 للنص، بصيغة hex صغيرة. */
    public static String sha256(String text) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] hash = md.digest(text.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : hash) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (Exception e) {
            throw new RuntimeException("SHA-256 not available", e);
        }
    }
}