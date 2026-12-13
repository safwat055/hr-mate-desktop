package com.safwat.hr.controller.hr.entitlements.allowance;

import com.fasterxml.jackson.core.type.TypeReference;
import com.safwat.hr.controller.hr.employee.dto.EmployeeProfileDto;
import com.safwat.hr.controller.hr.employee.dto.EmployeeSearchResult;
import com.safwat.hr.controller.hr.employee.dto.JobTitleEntryRequest;
import com.safwat.hr.controller.hr.employee.dto.SocialStatusEntryRequest;
import com.safwat.hr.controller.hr.employee.ui.EmployeeHistoryTable;
import com.safwat.hr.controller.hr.employee.ui.EmployeeRows.JobTitleRow;
import com.safwat.hr.controller.hr.employee.ui.EmployeeRows.SocialStatusRow;
import com.safwat.hr.controller.hr.employee.ui.JobTitleOption;
import com.safwat.hr.controller.hr.entitlements.allowance.AllowanceDefinition.ElementType;
import com.safwat.hr.controller.hr.entitlements.statutory.StatutoryDialogController;
import com.safwat.hr.controller.hr.leave.service.LeaveApiClient;
import com.safwat.hr.controller.hr.scale.dto.ScaleDto;
import com.safwat.hr.controller.hr.wages.EmployeeWagesScreenController;
import com.safwat.hr.network.ApiClient;
import com.safwat.hr.network.DownloadWithNotification;
import com.safwat.hr.shared.FXMLPaths;
import com.safwat.hr.shared.ui.SearchDialog;
import com.safwat.hr.shared.ui.SmartSearchHelper;
import com.safwat.hr.ui.TextFieldSetupHelper;
import com.safwat.hr.ui.util.AlertUtil;
import com.safwat.hr.ui.util.PDFView;
import com.safwat.hr.ui.util.TabManager;
import com.safwat.hr.ui.util.ViewManager;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.geometry.Insets;
import javafx.geometry.Side;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.scene.web.WebView;
import javafx.stage.Modality;

import java.math.BigDecimal;
import java.net.URL;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.stream.Collectors;

public class AllowanceFxController implements Initializable {

    // ── شريط البحث ──────────────────────────────────────────────
    @FXML
    private Button btn_back;
    @FXML
    private Button btn_supplementaryPdf;
    @FXML
    private Button btn_statutory, btn_openWage, btn_search;
    @FXML
    private TextField txt_nationalId;
    @FXML
    private ProgressIndicator progress_indicator;
    @FXML
    private Label lbl_error;
    @FXML
    private Button btn_reset;
    @FXML
    private Button btn_manageDefinitions;

    // ── التبويبات والمعاينة ─────────────────────────────────────
    @FXML
    private TabPane main_tabs;
    @FXML
    private WebView webView;
    @FXML
    private Button btn_syncAllowances;

    // ── تاب بيانات الموظف ───────────────────────────────────────
    @FXML
    private TextField txt_empName;
    @FXML
    private TextField txt_empNationalId;
    @FXML
    private TextField txt_empLawCode;
    @FXML
    private TextField txt_empLaw;
    @FXML
    private TextField txt_empStartDate;
    @FXML
    private TextField txt_empDegree;
    @FXML
    private TextField txt_empBasic30;
    @FXML
    private TextField txt_empBasic30From;
    @FXML
    private TextField txt_empGroup;
    @FXML
    private TextField txt_basic30Date;
    @FXML
    private TextField txt_basic30From;
    @FXML
    private Button btn_saveBasic30;

    // ── تاب البدلات ─────────────────────────────────────────────
    @FXML
    private TextField txt_calculationDate;
    @FXML
    private Button btn_recalculate, btn_exportPDF;
    @FXML
    private TextField txt_newAllowance;
    @FXML
    private Button btn_showAllowances;
    @FXML
    private Button btn_addAllowance;
    @FXML
    private Label lbl_total;

    // ── جدول البدلات ────────────────────────────────────────────
    @FXML
    private TableView<AllowanceResultDto.AllowanceLineDto> table_allowances;
    @FXML
    private TableColumn<AllowanceResultDto.AllowanceLineDto, String> col_nameAr;
    @FXML
    private TableColumn<AllowanceResultDto.AllowanceLineDto, ElementType> col_elementType;
    @FXML
    private TableColumn<AllowanceResultDto.AllowanceLineDto, BigDecimal> col_value;
    @FXML
    private TableColumn<AllowanceResultDto.AllowanceLineDto, LocalDate> col_effectiveFrom;
    @FXML
    private TableColumn<AllowanceResultDto.AllowanceLineDto, AllowanceResultDto.AllowanceLineDto.Source> col_source;
    @FXML
    private TableColumn<AllowanceResultDto.AllowanceLineDto, AllowanceResultDto.AllowanceLineDto> col_window;
    @FXML
    private TableColumn<AllowanceResultDto.AllowanceLineDto, Void> col_actions;
    @FXML
    private Button btn_manageSectors;

    // ── جداول الحالة الاجتماعية والوظائف ────────────────────────
    @FXML
    private HBox historyRow;
    @FXML
    private VBox socialStatusContainer;
    @FXML
    private VBox jobTitleContainer;

    // ── State ────────────────────────────────────────────────────
    private final LeaveApiClient employeeSearchApi = new LeaveApiClient();
    private String currentNationalId;
    private AllowanceResultDto currentResult;
    private ScaleDto cachedScaleDto;
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    private Long employeeId;
    private EmployeeHistoryTable<SocialStatusRow> socialTbl;
    private EmployeeHistoryTable<JobTitleRow> jobTbl;

    /**
     * البدلات المتاحة للإضافة — تُملأ من loadDefinitions.
     */
    private final ObservableList<AllowanceDefinition> availableAllowances =
            FXCollections.observableArrayList();

    /**
     * قائمة الاقتراحات المنسدلة.
     */
    private final ContextMenu suggestionsMenu = new ContextMenu();

    /**
     * كود البدل اللي المستخدم اختاره من الاقتراحات.
     */
    private String selectedAllowanceCode = null;

    // أكواد السطور الوهمية
    private static final String CODE_SUBTOTAL_ENT = "SUBTOTAL_ENTITLEMENTS";
    private static final String CODE_SUBTOTAL_DED = "SUBTOTAL_DEDUCTIONS";
    private static final String CODE_INFO_BASIC = "INFO_BASIC";
    private static final String CODE_INFO_VARIABLE = "INFO_VARIABLE";
    private static final String CODE_INFO_COMBINED = "INFO_COMBINED";
    private static final String CODE_NET = "NET";

    // ════════════════════════════════════════════════════════════
    //  Initialize
    // ════════════════════════════════════════════════════════════

    @Override
    public void initialize(URL url, ResourceBundle rb) {
        setupTable();
        setupDateField();
        setupAllowanceAutocomplete();
        setupEmployeeSearch();

        btn_back.setOnAction(_ -> showForm());
        btn_manageSectors.setOnAction(_ -> openSectorsDialog());
        txt_calculationDate.setText(LocalDate.now().format(DATE_FMT));

        btn_statutory.setOnAction(_ -> openStatutoryDialog());

        // ★ زر الاحتساب مربوط مرة واحدة فقط — بيبني/يحسب الـ config
        btn_recalculate.setOnAction(_ -> handleCalculate());

        btn_addAllowance.setOnAction(_ -> handleAddAllowance());
        btn_showAllowances.setOnAction(_ -> showAllAllowancesMenu());
        btn_reset.setOnAction(_ -> handleReset());
        btn_syncAllowances.setOnAction(_ -> handleSyncAllowances());
        btn_supplementaryPdf.setOnAction(_ -> handleExportSupplementaryPdf());
        if (btn_manageDefinitions != null) {
            btn_manageDefinitions.setOnAction(_ -> openDefinitionsDialog());
        }
        loadDefinitions();
        btn_exportPDF.setOnAction(_ -> handleExportPayslipPdf());

        setHistoryVisible(false);
        btn_openWage.setOnAction(_ -> openWageView());

        TextFieldSetupHelper.setupDateFields(txt_basic30Date);
        TextFieldSetupHelper.setupDateFields(txt_basic30From);
        btn_saveBasic30.setOnAction(_ -> handleSaveBasic30());

        showForm();
    }

    // ════════════════════════════════════════════════════════════
    //  حالة الواجهة (التبويبات / معاينة PDF)
    // ════════════════════════════════════════════════════════════

    private void showForm() {
        setShown(main_tabs, true);
        setShown(webView, false);
        setShown(btn_back, false);
        if (webView != null) {
            webView.getEngine().load("about:blank");
        }
    }

    private void showPreview() {
        setShown(main_tabs, false);
        setShown(webView, true);
        setShown(btn_back, true);
    }

    private static void setShown(Node node, boolean shown) {
        if (node == null) return;
        node.setVisible(shown);
        node.setManaged(shown);
    }

    private void showPdf(CompletableFuture<Path> request, Button trigger) {
        trigger.setDisable(true);
        clearError();

        request.whenComplete((path, ex) -> Platform.runLater(() -> {
            trigger.setDisable(false);
            if (ex != null) {
                showError("حدث خطأ أثناء التحميل: " + friendly(ex));
                return;
            }
            showPreview();
            PDFView.showIN(path.toString(), webView);
        }));
    }

    private static String friendly(Throwable ex) {
        Throwable root = ex instanceof CompletionException && ex.getCause() != null
                ? ex.getCause() : ex;
        return root.getMessage() != null ? root.getMessage() : root.getClass().getSimpleName();
    }

    // ════════════════════════════════════════════════════════════
    //  مزامنة البدلات
    // ════════════════════════════════════════════════════════════

    private void handleSyncAllowances() {
        if (currentNationalId == null || currentNationalId.isBlank()) {
            showError("ابحث عن موظف أولاً");
            return;
        }

        if (currentResult == null) {
            showError("لا يوجد سجل بدلات — اضغط \"احتساب\" أولاً");
            return;
        }

        btn_syncAllowances.setDisable(true);
        clearError();

        FxApiSupport.post(
                "/entitlements/allowances/employee/" + currentNationalId + "/sync-missing",
                Map.of(),
                AllowanceSyncResult.class,
                result -> {
                    btn_syncAllowances.setDisable(false);
                    if (result.addedNames().isEmpty() && result.removedNames().isEmpty()) {
                        AlertUtil.showInfo("مزامنة البدلات", "كل البدلات المستحقة متطابقة بالفعل");
                        return;
                    }
                    StringBuilder sb = new StringBuilder();
                    if (!result.addedNames().isEmpty()) {
                        sb.append("تمت إضافة:\n- ").append(String.join("\n- ", result.addedNames()));
                    }
                    if (!result.removedNames().isEmpty()) {
                        if (sb.length() > 0) sb.append("\n\n");
                        sb.append("تم حذف (غير مستحقة):\n- ")
                                .append(String.join("\n- ", result.removedNames()));
                    }
                    AlertUtil.showInfo("تمت المزامنة", sb.toString());
                    loadAllowances();
                },
                err -> {
                    btn_syncAllowances.setDisable(false);
                    AlertUtil.showError("فشلت المزامنة", err);
                }
        );
    }

    // ════════════════════════════════════════════════════════════
    //  البحث عن موظف
    // ════════════════════════════════════════════════════════════

    private void setupEmployeeSearch() {
        SearchDialog<EmployeeSearchResult> dialog = SearchDialog
                .builder(EmployeeSearchResult.class)
                .title("اختر موظفًا")
                .searchPlaceholder("اسم / رقم قومي / رقم وظيفي...")
                .column("الاسم", EmployeeSearchResult::fullName)
                .column("الرقم الوظيفي", EmployeeSearchResult::employeeNumber)
                .column("الرقم القومي", EmployeeSearchResult::nationalId);

        SmartSearchHelper.bind(
                txt_nationalId, btn_search,
                () -> {
                    String q = txt_nationalId.getText();
                    return q == null ? List.of() : employeeSearchApi.searchEmployees(q.trim());
                },
                dialog,
                this::onEmployeeSelected,
                SmartSearchHelper.FieldBind.of(txt_nationalId, EmployeeSearchResult::fullName));
    }

    private void onEmployeeSelected(EmployeeSearchResult emp) {
        selectEmployee(emp.nationalId());
    }

    /**
     * يختار الموظف ويحمّل بياناته. لو الموظف اتغير بيمسح الحالة القديمة الأول.
     * <p>★ البحث لا يبني config — فقط يحمّل البيانات الأساسية ويجرّب تحميل config موجود.
     */
    private void selectEmployee(String nationalId) {
        if (nationalId == null || nationalId.isBlank()) return;
        showForm();

        if (!nationalId.equals(currentNationalId)) {
            resetEmployeeState();
        }
        currentNationalId = nationalId;

        // ★ loadEmployeeDetailsAndProfile بقت بتستدعي loadExistingConfigOrNotify
        //   بعد ما cachedScaleDto يتوفر
        loadEmployeeDetailsAndProfile();
    }

    /**
     * يحمّل بيانات السلم + بيانات الموظف (جداول الحالة/الوظيفة).
     * بعد ما cachedScaleDto يتوفر، يستدعي loadExistingConfigOrNotify.
     */
    private void loadEmployeeDetailsAndProfile() {
        // ① بيانات السلم — أولاً (عشان cachedScaleDto يكون متاح)
        FxApiSupport.get(
                "/salary-scale/" + currentNationalId,
                ScaleDto.class,
                dto -> {
                    cachedScaleDto = dto;
                    applyEmployeeDetails(dto);

                    // ★ بعد ما cachedScaleDto اتوفر — جرّب تحميل config
                    loadExistingConfigOrNotify();
                },
                err -> {
                    // لو السلم فشل، جرّب config برضه (ممكن ينجح)
                    loadExistingConfigOrNotify();
                }
        );

        // ② بيانات الموظف (مستقل — parallel)
        FxApiSupport.get(
                "/employees/by-national-id/" + currentNationalId,
                EmployeeProfileDto.class,
                profile -> {
                    employeeId = profile.id();
                    rebuildHistoryTables(profile);
                    setHistoryVisible(true);
                },
                err -> setHistoryVisible(false)
        );
    }

    // ════════════════════════════════════════════════════════════
    //  تحميل config موجود / إشعار بالمتطلبات
    // ════════════════════════════════════════════════════════════

    /**
     * يحاول تحميل config موجود. لو مش موجود (404) → notification تحذيرية.
     * لو موجود → يعرض البدلات.
     */
    private void loadExistingConfigOrNotify() {
        if (currentNationalId == null || currentNationalId.isBlank()) return;

        LocalDate calcDate = getCalculationDate();
        String dateParam = calcDate != null ? "?date=" + calcDate.format(DATE_FMT) : "";

        showLoading(true);
        clearError();

        FxApiSupport.get(
                "/entitlements/employee/" + currentNationalId + dateParam,
                AllowanceResultDto.class,
                result -> {
                    showLoading(false);
                    currentResult = result;
                    fillAllowancesTable(result);
                    btn_reset.setVisible(true);
                    loadDefinitions();
                },
                err -> {
                    showLoading(false);
                    // ★ لو مفيش config — نبّه المستخدم
                    if (err != null && (err.contains("لا يوجد سجل بدلات")
                            || err.contains("اضغط") || err.contains("NoSuchElement"))) {
                        showPrerequisitesNotification();
                    } else {
                        showError(err);
                    }
                    // امسح الجدول
                    table_allowances.setItems(FXCollections.observableArrayList());
                    lbl_total.setText("0.00 ج");
                    currentResult = null;
                }
        );
    }

    /**
     * يعرض notification فيها:
     * - لو الوظيفة/الحالة ناقصة → يوجّه المستخدم لإضافتها
     * - لو موجودة → يوجّه المستخدم لضغط "احتساب"
     */
    private void showPrerequisitesNotification() {
        if (cachedScaleDto != null) {
            displayPrerequisitesNotification(cachedScaleDto);
            return;
        }

        // احتياطي — لو cachedScaleDto مش متاح لأي سبب
        FxApiSupport.get(
                "/salary-scale/" + currentNationalId,
                ScaleDto.class,
                dto -> {
                    cachedScaleDto = dto;
                    displayPrerequisitesNotification(dto);
                },
                err -> showError("تعذر جلب بيانات الموظف: " + err)
        );
    }

    private void displayPrerequisitesNotification(ScaleDto dto) {
        boolean hasJob = dto.getJobTitleHistory() != null && !dto.getJobTitleHistory().isEmpty();
        boolean hasStatus = dto.getMaritalStatusHistory() != null
                && !dto.getMaritalStatusHistory().isEmpty();

        List<String> missing = new ArrayList<>();
        if (!hasJob) missing.add("الوظيفة");
        if (!hasStatus) missing.add("الحالة الاجتماعية");

        if (!missing.isEmpty()) {
            // ★ ناقص → وجّه المستخدم لتاب "بيانات الموظف"
            AlertUtil.showWarning("بيانات ناقصة",
                    "الموظف لا يملك: " + String.join(" + ", missing) + ".\n\n"
                            + "اذهب لتاب \"بيانات الموظف\" وأضف السجل المطلوب أولاً، "
                            + "ثم اضغط \"احتساب\".");
            // بدّل لتاب بيانات الموظف
            main_tabs.getSelectionModel().select(0);
        } else {
            // ★ كل حاجة موجودة → وجّهه لضغط احتساب
            AlertUtil.showInfo("جاهز للاحتساب",
                    "بيانات الموظف مكتملة (وظيفة + حالة اجتماعية).\n"
                            + "اضغط زر \"احتساب\" لبناء سجل البدلات.");
        }
    }

    // ════════════════════════════════════════════════════════════
    //  الاحتساب (بناء config لو مش موجود + حساب)
    // ════════════════════════════════════════════════════════════

    @FXML
    private void handleCalculate() {
        if (currentNationalId == null || currentNationalId.isBlank()) {
            showError("ابحث عن موظف أولاً");
            return;
        }

        LocalDate calcDate = getCalculationDate();
        if (calcDate == null) {
            showError("أدخل تاريخ احتساب صحيح أولاً");
            return;
        }

        btn_recalculate.setDisable(true);
        clearError();

        String url = "/entitlements/employee/" + currentNationalId
                + "/calculate?date=" + calcDate.format(DATE_FMT);

        FxApiSupport.post(
                url,
                Map.of(),  // body فاضي — الـ date في query
                AllowanceResultDto.class,
                result -> {
                    btn_recalculate.setDisable(false);
                    currentResult = result;
                    fillAllowancesTable(result);
                    btn_reset.setVisible(true);
                    loadDefinitions();
                    showInfo("تم بناء سجل البدلات والاحتساب بنجاح");
                },
                err -> {
                    btn_recalculate.setDisable(false);
                    showError("تعذر الاحتساب: " + err);
                }
        );
    }

    private void resetEmployeeState() {
        cachedScaleDto = null;
        currentResult = null;
        employeeId = null;
        socialTbl = null;
        jobTbl = null;
        selectedAllowanceCode = null;
        socialStatusContainer.getChildren().clear();
        jobTitleContainer.getChildren().clear();
        setHistoryVisible(false);
        btn_reset.setVisible(false);
    }

    // ════════════════════════════════════════════════════════════
    //  PDF — مفردات المرتب
    // ════════════════════════════════════════════════════════════

    private void handleExportPayslipPdf() {
        String nationalId = currentNationalId;
        if (nationalId == null || nationalId.isBlank()) {
            showError("ابحث عن موظف أولاً");
            return;
        }

        LocalDate calcDate = getCalculationDate();
        if (calcDate == null) {
            showError("أدخل تاريخ احتساب صحيح أولاً");
            return;
        }

        String empName = (txt_empName != null && txt_empName.getText() != null)
                ? txt_empName.getText().trim()
                : nationalId;

        String path = "/entitlements/employee/" + nationalId
                + "/payslip/pdf?date=" + calcDate.format(DATE_FMT);

        showPdf(
                DownloadWithNotification.downloadPdfToTempAsync(
                        path,
                        "PAYSLIP_" + nationalId,
                        empName + " — " + calcDate.format(DATE_FMT),
                        "مفردات المرتب"),
                btn_exportPDF);
    }

    // ════════════════════════════════════════════════════════════
    //  Date Field
    // ════════════════════════════════════════════════════════════

    private void setupDateField() {
        TextFieldSetupHelper.setupDateFields(txt_calculationDate);
    }

    private LocalDate getCalculationDate() {
        return TextFieldSetupHelper.parseDateInput(txt_calculationDate.getText());
    }

    // ════════════════════════════════════════════════════════════
    //  Allowance Autocomplete
    // ════════════════════════════════════════════════════════════

    private void setupAllowanceAutocomplete() {
        txt_newAllowance.textProperty().addListener((_, _, newVal) -> {
            selectedAllowanceCode = null;
            if (newVal == null || newVal.isBlank()) {
                suggestionsMenu.hide();
                return;
            }
            String q = newVal.trim().toLowerCase();

            List<AllowanceDefinition> matched = availableAllowances.stream()
                    .filter(a -> {
                        boolean nameMatch = a.getNameAr() != null
                                && a.getNameAr().toLowerCase().contains(q);
                        boolean codeMatch = a.getCode() != null
                                && a.getCode().toLowerCase().contains(q);
                        return nameMatch || codeMatch;
                    })
                    .limit(12)
                    .toList();

            if (matched.isEmpty()) {
                suggestionsMenu.hide();
                return;
            }

            suggestionsMenu.getItems().clear();
            for (AllowanceDefinition a : matched) {
                MenuItem item = new MenuItem(a.getNameAr());
                item.setOnAction(_ -> {
                    txt_newAllowance.setText(a.getNameAr());
                    selectedAllowanceCode = a.getCode();
                    Platform.runLater(() ->
                            txt_newAllowance.positionCaret(txt_newAllowance.getText().length()));
                    suggestionsMenu.hide();
                });
                suggestionsMenu.getItems().add(item);
            }

            if (txt_newAllowance.isFocused() && !suggestionsMenu.isShowing()) {
                suggestionsMenu.show(txt_newAllowance, Side.BOTTOM, 0, 0);
            }
        });

        txt_newAllowance.focusedProperty().addListener((obs, was, isNow) -> {
            if (!isNow) {
                Platform.runLater(suggestionsMenu::hide);
            }
        });

        txt_newAllowance.setOnKeyPressed(e -> {
            switch (e.getCode()) {
                case ESCAPE -> suggestionsMenu.hide();
                case DOWN -> {
                    if (!suggestionsMenu.getItems().isEmpty()) {
                        suggestionsMenu.getItems().getFirst().fire();
                    }
                }
                default -> { /* no-op */ }
            }
        });
    }

    private void showAllAllowancesMenu() {
        if (availableAllowances.isEmpty()) {
            showError("لا توجد بدلات متاحة للإضافة");
            return;
        }

        suggestionsMenu.getItems().clear();
        for (AllowanceDefinition a : availableAllowances) {
            MenuItem item = new MenuItem(a.getNameAr());
            item.setOnAction(_ -> {
                txt_newAllowance.setText(a.getNameAr());
                selectedAllowanceCode = a.getCode();
                suggestionsMenu.hide();
            });
            suggestionsMenu.getItems().add(item);
        }

        if (!suggestionsMenu.isShowing()) {
            suggestionsMenu.show(txt_newAllowance, Side.BOTTOM, 0, 0);
        }
    }

    private AllowanceDefinition resolveSelectedAllowance() {
        String typed = txt_newAllowance.getText();
        if (typed == null || typed.isBlank()) return null;
        typed = typed.trim();

        if (selectedAllowanceCode != null) {
            final String code = selectedAllowanceCode;
            AllowanceDefinition byCode = availableAllowances.stream()
                    .filter(a -> code.equals(a.getCode()))
                    .findFirst()
                    .orElse(null);
            if (byCode != null) return byCode;
        }

        final String q = typed;
        return availableAllowances.stream()
                .filter(a -> q.equals(a.getNameAr()) || q.equals(a.getCode()))
                .findFirst()
                .orElse(null);
    }

    // ════════════════════════════════════════════════════════════
    //  PDF — الحافز التكميلي
    // ════════════════════════════════════════════════════════════

    private void handleExportSupplementaryPdf() {
        if (currentNationalId == null || currentNationalId.isBlank()) {
            showError("ابحث عن موظف أولاً");
            return;
        }

        String empName = (txt_empName != null && txt_empName.getText() != null)
                ? txt_empName.getText().trim()
                : currentNationalId;

        String path = "/entitlements/employee/" + currentNationalId
                + "/supplementary-bonus/pdf";

        showPdf(
                DownloadWithNotification.downloadPdfToTempAsync(
                        path,
                        "SUPPLEMENTARY_" + currentNationalId,
                        empName,
                        "الحافز التكميلي"),
                btn_supplementaryPdf);
    }

    // ════════════════════════════════════════════════════════════
    //  Load Allowances — إعادة تحميل config موجود
    //  (تُستخدم بعد add / delete / sync / ticket / override)
    // ════════════════════════════════════════════════════════════

    private void loadAllowances() {
        if (currentNationalId == null) return;

        LocalDate calcDate = getCalculationDate();
        String dateParam = calcDate != null
                ? "?date=" + calcDate.format(DATE_FMT)
                : "";

        showLoading(true);
        clearError();

        FxApiSupport.get(
                "/entitlements/employee/" + currentNationalId + dateParam,
                AllowanceResultDto.class,
                result -> {
                    showLoading(false);
                    currentResult = result;
                    fillAllowancesTable(result);
                    btn_reset.setVisible(true);
                    loadDefinitions();
                },
                err -> {
                    showLoading(false);
                    // ★ لو الـ config اختفى (مثلاً بعد reset) — نبّه المستخدم
                    if (err != null && (err.contains("لا يوجد سجل بدلات")
                            || err.contains("اضغط") || err.contains("NoSuchElement"))) {
                        currentResult = null;
                        table_allowances.setItems(FXCollections.observableArrayList());
                        lbl_total.setText("0.00 ج");
                        showPrerequisitesNotification();
                    } else {
                        showError(err);
                    }
                }
        );
    }

    private void loadDefinitions() {
        FxApiSupport.getList(
                "/entitlements/allowances/definitions",
                new TypeReference<List<AllowanceDefinition>>() {
                },
                defs -> {
                    List<String> existing = currentResult != null
                            ? currentResult.allowances().stream()
                            .map(AllowanceResultDto.AllowanceLineDto::code).toList()
                            : List.of();

                    availableAllowances.setAll(
                            defs.stream()
                                    .filter(d -> !existing.contains(d.getCode()))
                                    .sorted(Comparator.comparing(AllowanceDefinition::getNameAr))
                                    .collect(Collectors.toList())
                    );
                },
                err -> {
                }
        );
    }

    // ════════════════════════════════════════════════════════════
    //  Employee Details
    // ════════════════════════════════════════════════════════════

    private void applyEmployeeDetails(ScaleDto dto) {
        txt_empName.setText(dto.getEmpName());
        txt_empNationalId.setText(dto.getNationalId());
        txt_empLawCode.setText(dto.getJobTitleHistory() != null
                && !dto.getJobTitleHistory().isEmpty()
                ? dto.getJobTitleHistory().lastEntry().getValue() : "—");
        txt_empLaw.setText(dto.getLaw() != null ? dto.getLaw().toString() : "—");
        txt_empStartDate.setText(dto.getStartDate() != null
                ? dto.getStartDate().format(DATE_FMT) : "—");
        txt_empBasic30.setText(dto.getBasic30Value() != null
                ? dto.getBasic30Value().toPlainString() : "—");
        txt_empBasic30From.setText(dto.getBasic30From() != null
                ? dto.getBasic30From().format(DATE_FMT) : "—");
        txt_empGroup.setText(dto.getQualitativeGroup() != null
                ? dto.getQualitativeGroup() : "—");
        if (dto.getTimeline() != null && !dto.getTimeline().isEmpty()) {
            txt_empDegree.setText(dto.getTimeline().getLast().getDegreeLabel());
        }
    }

    // ════════════════════════════════════════════════════════════
    //  جداول الحالة الاجتماعية والوظائف
    // ════════════════════════════════════════════════════════════

    private void rebuildHistoryTables(EmployeeProfileDto profile) {

        // ── ① الحالة الاجتماعية ──
        List<SocialStatusRow> statusRows =
                profile.socialStatusHistory() == null ? List.of() :
                        profile.socialStatusHistory().stream()
                                .map(SocialStatusRow::from)
                                .toList();

        socialTbl = new EmployeeHistoryTable<>(
                "الحالة الاجتماعية",
                SocialStatusRow::new,
                SocialStatusRow.columns(),
                statusRows,
                this::saveSocialStatus
        );
        socialStatusContainer.getChildren().setAll(socialTbl.build());

        // ── ② الوظائف ──
        List<JobTitleOption> sectorJobTitles = List.of();
        if (profile.sectorId() != null) {
            sectorJobTitles = loadJobTitlesForSector(profile.sectorId());
        }

        List<JobTitleRow> jobRows =
                profile.jobTitleHistory() == null ? List.of() :
                        profile.jobTitleHistory().stream()
                                .map(JobTitleRow::from)
                                .toList();

        jobTbl = new EmployeeHistoryTable<>(
                "الوظائف",
                JobTitleRow::new,
                JobTitleRow.columns(sectorJobTitles),
                jobRows,
                this::saveJobTitles
        );
        jobTitleContainer.getChildren().setAll(jobTbl.build());
    }

    private List<JobTitleOption> loadJobTitlesForSector(Long sectorId) {
        try {
            JobTitleOption[] opts = ApiClient.get(
                    "/job-titles?sectorId=" + sectorId + "&active=true",
                    JobTitleOption[].class).getData();
            return opts == null ? List.of() : List.of(opts);
        } catch (Exception ex) {
            return List.of();
        }
    }

    private void setHistoryVisible(boolean visible) {
        if (historyRow == null) return;
        historyRow.setVisible(visible);
        historyRow.setManaged(visible);
    }

    // ════════════════════════════════════════════════════════════
    //  حفظ الحالة الاجتماعية
    // ════════════════════════════════════════════════════════════

    private void saveSocialStatus(List<SocialStatusRow> rows) throws Exception {
        if (employeeId == null) {
            throw new IllegalStateException("الموظف غير محمّل — أعد البحث أولاً");
        }

        List<SocialStatusEntryRequest> requests = rows.stream()
                .map(SocialStatusRow::toRequest)
                .toList();

        EmployeeProfileDto updated = ApiClient.put(
                "/employees/" + employeeId + "/social-status/bulk",
                requests,
                EmployeeProfileDto.class
        ).getData();

        if (socialTbl != null && updated.socialStatusHistory() != null) {
            socialTbl.reload(
                    updated.socialStatusHistory().stream()
                            .map(SocialStatusRow::from)
                            .toList());
        }

        cachedScaleDto = null;
        showInfo("تم حفظ الحالة الاجتماعية — اضغط \"احتساب\" لتحديث البدلات");
    }

    // ════════════════════════════════════════════════════════════
    //  حفظ الوظائف
    // ════════════════════════════════════════════════════════════

    private void saveJobTitles(List<JobTitleRow> rows) throws Exception {
        if (employeeId == null) {
            throw new IllegalStateException("الموظف غير محمّل — أعد البحث أولاً");
        }

        List<JobTitleEntryRequest> requests = rows.stream()
                .map(JobTitleRow::toRequest)
                .toList();

        EmployeeProfileDto updated = ApiClient.put(
                "/employees/" + employeeId + "/job-title/bulk",
                requests,
                EmployeeProfileDto.class
        ).getData();

        if (jobTbl != null && updated.jobTitleHistory() != null) {
            jobTbl.reload(
                    updated.jobTitleHistory().stream()
                            .map(JobTitleRow::from)
                            .toList());
        }

        cachedScaleDto = null;
        showInfo("تم حفظ الوظائف — اضغط \"احتساب\" لتحديث البدلات");
    }

    // ════════════════════════════════════════════════════════════
    //  Fill Table
    // ════════════════════════════════════════════════════════════

    private void fillAllowancesTable(AllowanceResultDto result) {
        List<AllowanceResultDto.AllowanceLineDto> displayLines = new ArrayList<>();

        // (1) بنود الاستحقاق
        List<AllowanceResultDto.AllowanceLineDto> entitlements = result.allowances().stream()
                .filter(l -> !l.displayOnly())
                .filter(l -> l.elementType() == ElementType.ENTITLEMENT)
                .sorted(Comparator.comparing(AllowanceResultDto.AllowanceLineDto::nameAr))
                .toList();
        displayLines.addAll(entitlements);

        // (2) جملة المستحق
        if (!entitlements.isEmpty()) {
            displayLines.add(buildSubtotal(
                    CODE_SUBTOTAL_ENT,
                    "جملة المستحق",
                    nvl(result.totalEntitlements()),
                    ElementType.ENTITLEMENT));
        }

        // (3) الأوعية التأمينية
        BigDecimal basic = nvl(result.insurableBasic());
        BigDecimal variable = nvl(result.insurableVariable());
        BigDecimal combined = nvl(result.insurableCombined());

        if (basic.signum() > 0) {
            displayLines.add(buildInfo(CODE_INFO_BASIC, "الاجر الاساسى", basic));
        }
        if (variable.signum() > 0) {
            displayLines.add(buildInfo(CODE_INFO_VARIABLE, "الاجر المتغير", variable));
        }
        if (combined.signum() > 0) {
            displayLines.add(buildInfo(CODE_INFO_COMBINED, "اجر الاشتراك", combined));
        }

        // (4) بنود الاستقطاع
        List<AllowanceResultDto.AllowanceLineDto> deductions = result.allowances().stream()
                .filter(l -> !l.displayOnly())
                .filter(l -> l.elementType() == ElementType.DEDUCTION
                        || l.elementType() == ElementType.TAX
                        || l.elementType() == ElementType.STAMP
                        || l.elementType() == ElementType.INSURANCE)
                .sorted(Comparator.comparing(AllowanceResultDto.AllowanceLineDto::nameAr))
                .toList();
        displayLines.addAll(deductions);

        // (5) جملة الاستقطاعات
        if (!deductions.isEmpty()) {
            displayLines.add(buildSubtotal(
                    CODE_SUBTOTAL_DED,
                    "جملة الاستقطاعات",
                    nvl(result.totalDeductions()).negate(),
                    ElementType.DEDUCTION));
        }

        // (6) تأمينات الحكومة (display only)
        List<AllowanceResultDto.AllowanceLineDto> govLines = result.allowances().stream()
                .filter(AllowanceResultDto.AllowanceLineDto::displayOnly)
                .sorted(Comparator.comparing(AllowanceResultDto.AllowanceLineDto::nameAr))
                .toList();
        displayLines.addAll(govLines);

        // (7) الصافي
        displayLines.add(buildNet(CODE_NET, "الصافي", nvl(result.netAmount())));

        table_allowances.setItems(FXCollections.observableArrayList(displayLines));
        lbl_total.setText(nvl(result.netAmount()).toPlainString() + " ج");
    }

    // ── Builders للسطور الوهمية ──

    private AllowanceResultDto.AllowanceLineDto virtualLine(
            String code, String nameAr, BigDecimal value, ElementType et) {
        return new AllowanceResultDto.AllowanceLineDto(
                code, nameAr, value,
                null,
                AllowanceResultDto.AllowanceLineDto.Source.AUTO,
                null,
                et,
                null,
                false, false, false,
                true);
    }

    private AllowanceResultDto.AllowanceLineDto buildSubtotal(
            String code, String nameAr, BigDecimal value, ElementType et) {
        return virtualLine(code, nameAr, value, et);
    }

    private AllowanceResultDto.AllowanceLineDto buildInfo(
            String code, String nameAr, BigDecimal value) {
        return virtualLine(code, nameAr, value, ElementType.ENTITLEMENT);
    }

    private AllowanceResultDto.AllowanceLineDto buildNet(
            String code, String nameAr, BigDecimal value) {
        return virtualLine(code, nameAr, value, ElementType.ENTITLEMENT);
    }

    // ════════════════════════════════════════════════════════════
    //  Setup Table
    // ════════════════════════════════════════════════════════════

    private void setupTable() {
        // اسم البدل
        col_nameAr.setCellValueFactory(d ->
                new javafx.beans.property.SimpleStringProperty(d.getValue().nameAr()));
        col_nameAr.setCellFactory(tc -> new TableCell<>() {
            @Override
            protected void updateItem(String name, boolean empty) {
                super.updateItem(name, empty);
                if (empty || name == null) {
                    setText(null);
                    setStyle("");
                    return;
                }
                setText(name);
                AllowanceResultDto.AllowanceLineDto item =
                        getTableView().getItems().get(getIndex());
                setStyle(nameStyle(item));
            }
        });

        // عمود النوع
        col_elementType.setCellValueFactory(d ->
                new javafx.beans.property.SimpleObjectProperty<>(d.getValue().elementType()));
        col_elementType.setCellFactory(tc -> new TableCell<>() {
            @Override
            protected void updateItem(ElementType et, boolean empty) {
                super.updateItem(et, empty);
                if (empty || et == null) {
                    setText(null);
                    setStyle("");
                    return;
                }
                AllowanceResultDto.AllowanceLineDto item =
                        getTableView().getItems().get(getIndex());
                if (isVirtualLine(item.code())) {
                    setText(null);
                    setStyle("-fx-alignment: CENTER;");
                    return;
                }
                setText(elementTypeLabel(et));
                setStyle("-fx-alignment: CENTER;");
            }
        });

        // عمود القيمة
        col_value.setCellValueFactory(d ->
                new javafx.beans.property.SimpleObjectProperty<>(d.getValue().value()));
        col_value.setCellFactory(tc -> new TableCell<>() {
            @Override
            protected void updateItem(BigDecimal val, boolean empty) {
                super.updateItem(val, empty);
                if (empty || val == null) {
                    setText(null);
                    setStyle("-fx-alignment: CENTER;");
                    return;
                }
                setText(val.abs().toPlainString());
                setStyle("-fx-alignment: CENTER;");
            }
        });

        // من تاريخ
        col_effectiveFrom.setCellValueFactory(d ->
                new javafx.beans.property.SimpleObjectProperty<>(d.getValue().effectiveFrom()));
        col_effectiveFrom.setCellFactory(tc -> new TableCell<>() {
            @Override
            protected void updateItem(LocalDate date, boolean empty) {
                super.updateItem(date, empty);
                setText(empty || date == null ? null : date.format(DATE_FMT));
                setStyle("-fx-alignment: CENTER;");
            }
        });

        // 🆕 فترة الاستحقاق (للعرض فقط — التعديل من شاشة "تعديل" )
        col_window.setCellValueFactory(d ->
                new javafx.beans.property.SimpleObjectProperty<>(d.getValue()));
        col_window.setCellFactory(tc -> new TableCell<>() {
            @Override
            protected void updateItem(AllowanceResultDto.AllowanceLineDto line, boolean empty) {
                super.updateItem(line, empty);
                setStyle("-fx-alignment: CENTER;");

                if (empty || line == null || isVirtualLine(line.code())) {
                    setText(null);
                    return;
                }
                setText(windowText(line.activeFrom(), line.activeTo()));
            }
        });

        // المصدر
        col_source.setCellValueFactory(d ->
                new javafx.beans.property.SimpleObjectProperty<>(d.getValue().source()));
        col_source.setCellFactory(tc -> new TableCell<>() {
            @Override
            protected void updateItem(AllowanceResultDto.AllowanceLineDto.Source src, boolean empty) {
                super.updateItem(src, empty);
                if (empty || src == null) {
                    setGraphic(null);
                    setText(null);
                    return;
                }
                AllowanceResultDto.AllowanceLineDto item =
                        getTableView().getItems().get(getIndex());
                if (isVirtualLine(item.code())) {
                    setGraphic(null);
                    setText(null);
                    return;
                }
                Label badge = new Label(sourceLabel(src));
                badge.setStyle(sourceBadgeStyle(src));
                badge.setPadding(new Insets(2, 8, 2, 8));
                setGraphic(badge);
                setText(null);
                setStyle("-fx-alignment: CENTER;");
            }
        });

        // الإجراءات
        col_actions.setCellFactory(tc -> new TableCell<>() {
            private final Button btnEdit = new Button("✏ تعديل");
            private final Button btnDelete = new Button("🗑");

            {
                btnEdit.getStyleClass().add("btn-purple");
                btnEdit.setPrefHeight(26);
                btnEdit.setPrefWidth(75);
                btnDelete.getStyleClass().add("btn-danger");
                btnDelete.setPrefHeight(26);
                btnDelete.setPrefWidth(36);
                btnEdit.setOnAction(e -> {
                    AllowanceResultDto.AllowanceLineDto line =
                            getTableView().getItems().get(getIndex());
                    if (line.calcType() == AllowanceDefinition.CalcType.TICKET_CASH) {
                        openTicketDialog(line.code(), line.nameAr());
                    } else {
                        openOverrideDialog(line);
                    }
                });
                btnDelete.setOnAction(e -> handleDeleteAllowance(
                        getTableView().getItems().get(getIndex()).code()));
            }

            @Override
            protected void updateItem(Void v, boolean empty) {
                super.updateItem(v, empty);
                if (empty) {
                    setGraphic(null);
                    return;
                }
                AllowanceResultDto.AllowanceLineDto item =
                        getTableView().getItems().get(getIndex());

                if (isVirtualLine(item.code())) {
                    setGraphic(null);
                    return;
                }

                boolean excluded = item.source() == AllowanceResultDto.AllowanceLineDto.Source.EXCLUDED;
                boolean displayOnly = item.displayOnly();
                btnEdit.setDisable(excluded || displayOnly);
                btnDelete.setDisable(displayOnly);
                HBox box = new HBox(6, btnEdit, btnDelete);
                box.setStyle("-fx-alignment: CENTER;");
                setGraphic(box);
            }
        });
    }

    private void openTicketDialog(String code, String nameAr) {
        ViewManager.openIndependentView(
                "/com/safwat/hr/controller/hr/entitlements/allowance/AllowanceTicketDialog.fxml",
                "فترات التذاكر",
                null,
                Modality.APPLICATION_MODAL,
                false,
                (ctrl, stage) -> {
                    stage.setTitle("فترات التذاكر: " + nameAr);
                    ((AllowanceTicketDialogController) ctrl)
                            .init(code, nameAr, currentNationalId, this::loadAllowances);
                }
        );
    }

    // ════════════════════════════════════════════════════════════
    //  API Ops
    // ════════════════════════════════════════════════════════════

    private void handleAddAllowance() {

        if (currentNationalId == null || currentNationalId.isBlank()) {
            showError("ابحث عن موظف أولاً قبل إضافة أي بدل");
            return;
        }

        if (currentResult == null) {
            showError("لا يوجد سجل بدلات — اضغط \"احتساب\" أولاً");
            return;
        }

        AllowanceDefinition selected = resolveSelectedAllowance();
        if (selected == null) {
            String typed = txt_newAllowance.getText();
            if (typed == null || typed.isBlank()) {
                showError("اكتب اسم البدل أو اختره من القائمة");
            } else {
                showError("لم يتم العثور على بدل مطابق: " + typed);
            }
            return;
        }

        // value = null → البدل يتحسب تلقائي. فترة الاستحقاق (بداية/نهاية) بتتحدد
        // بعد الإضافة من زر "تعديل" (شاشة AllowanceOverrideDialog).
        AllowanceResultDto.AddAllowanceRequest req = new AllowanceResultDto.AddAllowanceRequest(
                selected.getCode(),
                null,
                null,
                null
        );

        btn_addAllowance.setDisable(true);
        clearError();
        FxApiSupport.post(
                "/entitlements/allowances/employee/" + currentNationalId + "/allowance",
                req,
                Boolean.class,
                saved -> {
                    btn_addAllowance.setDisable(false);
                    txt_newAllowance.clear();
                    selectedAllowanceCode = null;
                    loadAllowances();
                    if (selected.getCalcType() == AllowanceDefinition.CalcType.TICKET_CASH) {
                        openTicketDialog(selected.getCode(), selected.getNameAr());
                    }
                },
                err -> {
                    btn_addAllowance.setDisable(false);
                    showError("خطأ في الإضافة: " + err);
                }
        );
    }

    private String windowText(LocalDate from, LocalDate to) {
        if (from == null && to == null) return "—";
        if (from != null && to != null) return from.format(DATE_FMT) + "  →  " + to.format(DATE_FMT);
        if (from != null) return "من " + from.format(DATE_FMT);
        return "حتى " + to.format(DATE_FMT);
    }

    private void handleDeleteAllowance(String code) {
        if (isVirtualLine(code)) return;

        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION,
                "هل تريد حذف البدل من قائمة الموظف؟\nيمكن استرجاعه بعد إعادة الضبط.",
                ButtonType.YES, ButtonType.NO);
        confirm.setTitle("تأكيد الحذف");
        confirm.setHeaderText(null);
        confirm.showAndWait().ifPresent(btn -> {
            if (btn == ButtonType.YES) {
                FxApiSupport.delete(
                        "/entitlements/allowances/employee/" + currentNationalId
                                + "/allowance/" + code,
                        this::loadAllowances,
                        this::showError
                );
            }
        });
    }

    /**
     * إعادة الضبط: تمسح الـ config من الباك، ثم تعيد بناءه عبر "احتساب".
     * (لا نستخدم loadAllowances هنا لأن الـ config بقى غير موجود بعد المسح)
     */
    private void handleReset() {
        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION,
                "إعادة الضبط ستحذف كل التعديلات اليدوية وتعيد البناء التلقائي.",
                ButtonType.YES, ButtonType.NO);
        confirm.setTitle("تأكيد إعادة الضبط");
        confirm.setHeaderText(null);
        confirm.showAndWait().ifPresent(btn -> {
            if (btn == ButtonType.YES) {
                FxApiSupport.delete(
                        "/entitlements/allowances/employee/" + currentNationalId + "/reset",
                        () -> {
                            // ★ بعد المسح — ابني config من جديد
                            handleCalculate();
                        },
                        this::showError
                );
            }
        });
    }

    // ════════════════════════════════════════════════════════════
    //  Helpers
    // ════════════════════════════════════════════════════════════

    private boolean isVirtualLine(String code) {
        if (code == null) return false;
        return code.startsWith("SUBTOTAL_")
                || code.startsWith("INFO_")
                || CODE_NET.equals(code);
    }

    private String nameStyle(AllowanceResultDto.AllowanceLineDto line) {
        String code = line.code();
        if (code == null) return "";

        if (CODE_NET.equals(code)) {
            return "-fx-font-weight:bold; -fx-font-size:14; -fx-text-fill:#1b5e20;";
        }
        if (code.startsWith("SUBTOTAL_")) {
            return "-fx-font-weight:bold; -fx-font-size:13; -fx-text-fill:#000;";
        }
        if (code.startsWith("INFO_")) {
            return "-fx-font-weight:bold; -fx-text-fill:#0d47a1;";
        }
        if (line.displayOnly()) {
            return "-fx-text-fill:#888; -fx-font-style:italic;";
        }
        return "";
    }

    private String valueStyle(AllowanceResultDto.AllowanceLineDto line) {
        String code = line.code();

        if (CODE_NET.equals(code)) {
            return "-fx-text-fill:#1b5e20; -fx-font-weight:bold; -fx-font-size:14;";
        }
        if (code != null && code.startsWith("SUBTOTAL_")) {
            return "-fx-text-fill:#000; -fx-font-weight:bold; -fx-font-size:13;";
        }
        if (code != null && code.startsWith("INFO_")) {
            return "-fx-text-fill:#0d47a1; -fx-font-weight:bold;";
        }
        if (line.displayOnly()) {
            return "-fx-text-fill:#888; -fx-font-style:italic;";
        }
        if (line.value() != null && line.value().signum() < 0) {
            return "-fx-text-fill:#c62828; -fx-font-weight:bold;";
        }
        return "-fx-text-fill:#2e7d32; -fx-font-weight:bold;";
    }

    private String elementTypeLabel(ElementType et) {
        return switch (et) {
            case ENTITLEMENT -> "استحقاق";
            case DEDUCTION -> "استقطاع";
            case INSURANCE -> "تأمينات";
            case TAX -> "ضريبة";
            case STAMP -> "دمغة";
        };
    }

    private String elementTypeBadgeStyle(ElementType et) {
        String base = "-fx-background-radius:4; -fx-font-weight:bold; -fx-text-fill:white; -fx-font-size:11;";
        return base + switch (et) {
            case ENTITLEMENT -> "-fx-background-color:#2e7d32;";
            case DEDUCTION -> "-fx-background-color:#c62828;";
            case INSURANCE -> "-fx-background-color:#1565c0;";
            case TAX -> "-fx-background-color:#6a1b9a;";
            case STAMP -> "-fx-background-color:#e65100;";
        };
    }

    private String sourceLabel(AllowanceResultDto.AllowanceLineDto.Source src) {
        return switch (src) {
            case AUTO -> "تلقائي";
            case MANUAL -> "يدوي";
            case EXCLUDED -> "مستثنى";
            case OUT_OF_PERIOD -> "خارج الفترة";
        };
    }

    private String sourceBadgeStyle(AllowanceResultDto.AllowanceLineDto.Source src) {
        String base = "-fx-background-radius:4; -fx-font-weight:bold; -fx-text-fill:white; -fx-font-size:11;";
        return base + switch (src) {
            case AUTO -> "-fx-background-color:#607d8b;";
            case MANUAL -> "-fx-background-color:#1976d2;";
            case EXCLUDED -> "-fx-background-color:#e65100;";
            case OUT_OF_PERIOD -> "-fx-background-color:#8d6e63;";
        };
    }

    private void showLoading(boolean show) {
        progress_indicator.setVisible(show);
    }

    private void showInfo(String msg) {
        lbl_error.setStyle("-fx-text-fill:#2e7d32; -fx-font-weight:bold;");
        lbl_error.setText(msg);
        lbl_error.setVisible(true);

        javafx.animation.PauseTransition pause =
                new javafx.animation.PauseTransition(javafx.util.Duration.seconds(5));
        pause.setOnFinished(_ -> clearError());
        pause.play();
    }

    private void showError(String msg) {
        lbl_error.setStyle("-fx-text-fill:#c62828; -fx-font-weight:bold;");
        lbl_error.setText(msg);
        lbl_error.setVisible(true);
    }

    private void clearError() {
        lbl_error.setText("");
        lbl_error.setVisible(false);
        lbl_error.setStyle(null);
    }

    private static BigDecimal nvl(BigDecimal v) {
        return v != null ? v : BigDecimal.ZERO;
    }

    /**
     * يُستدعى من شاشة الأجور أو أي تاب تاني لفتح الشاشة على موظف محدد.
     */
    public void setInitialNationalId(String nationalId) {
        if (nationalId == null || nationalId.isBlank()) return;
        String nid = nationalId.trim();
        txt_nationalId.setText(nid);
        selectEmployee(nid);
    }

    // ════════════════════════════════════════════════════════════
    //  Dialogs
    // ════════════════════════════════════════════════════════════

    private void openOverrideDialog(AllowanceResultDto.AllowanceLineDto line) {
        ViewManager.openIndependentView(
                "/com/safwat/hr/controller/hr/entitlements/allowance/AllowanceOverrideDialog.fxml",
                "تعديل فترات البدل",
                null,
                Modality.APPLICATION_MODAL,
                false,
                (ctrl, stage) -> {
                    stage.setTitle("تعديل فترات: " + line.nameAr());
                    ((AllowanceOverrideDialogController) ctrl)
                            .init(line, currentNationalId, () -> loadAllowances());
                }
        );
    }

    private void openDefinitionsDialog() {
        ViewManager.openIndependentView(
                new FXMLPaths().getAllowanceDefinitionDialog(),
                "إدارة قواعد البدلات",
                null,
                Modality.APPLICATION_MODAL,
                true,
                (ctrl, stage) -> ((AllowanceDefinitionDialogController) ctrl)
                        .init(() -> {
                            if (currentNationalId != null) loadDefinitions();
                        })
        );
    }

    private void openWageView() {
        if (currentNationalId == null || currentNationalId.isBlank()) {
            showError("ابحث عن موظف أولاً");
            return;
        }
        String nationalId = currentNationalId;
        TabManager.loadFXMLInMainTab(new FXMLPaths().getWagesView(), "سجل الاجور", true,
                controller -> {
                    if (controller instanceof EmployeeWagesScreenController c) {
                        c.setInitialNationalId(nationalId);
                    }
                });
    }

    private void openStatutoryDialog() {
        ViewManager.openIndependentView(
                new FXMLPaths().getStatutoryDialogView(),
                "إدارة الاستقطاعات القانونية",
                null,
                Modality.APPLICATION_MODAL,
                true,
                (ctrl, stage) -> ((StatutoryDialogController) ctrl).init(() -> {
                })
        );
    }

    private void openSectorsDialog() {
        ViewManager.openIndependentView(
                new FXMLPaths().getSectorView(),
                "إدارة القطاعات والوظائف",
                null,
                Modality.APPLICATION_MODAL,
                true,
                null
        );
    }

    // ════════════════════════════════════════════════════════════
    //  حفظ basic_30_date و basic_30_from
    // ════════════════════════════════════════════════════════════

    private void handleSaveBasic30() {

        if (currentNationalId == null || currentNationalId.isBlank()) {
            showError("ابحث عن موظف أولاً");
            return;
        }

        LocalDate basic30Date = TextFieldSetupHelper.parseDateInput(txt_basic30Date.getText());
        LocalDate basic30From = TextFieldSetupHelper.parseDateInput(txt_basic30From.getText());

        if (basic30Date == null) {
            showError("أدخل تاريخ 30/6 بصيغة صحيحة (yyyy-MM-dd)");
            return;
        }

        btn_saveBasic30.setDisable(true);
        clearError();

        Map<String, Object> body = new HashMap<>();
        body.put("basic30Date", basic30Date.toString());
        body.put("basic30From", basic30From != null ? basic30From.toString() : null);

        try {
            ApiClient.put(
                    "/salary-scale/" + currentNationalId + "/basic-30",
                    body,
                    Void.class
            );

            cachedScaleDto = null;
            // ★ نعيد تحميل البيانات الأساسية + محاولة تحميل config موجود
            //   (مش loadAllowances، لأن الـ config ممكن يكون مش موجود)
            loadEmployeeDetailsAndProfile();
            showInfo("تم حفظ بيانات 30/6 بنجاح");

        } catch (Exception ex) {
            showError("تعذر الحفظ: " + extractMessage(ex));
        } finally {
            btn_saveBasic30.setDisable(false);
        }
    }

    private String extractMessage(Exception ex) {
        String msg = ex.getMessage();
        return (msg == null || msg.isBlank()) ? "حدث خطأ غير متوقع" : msg;
    }
}