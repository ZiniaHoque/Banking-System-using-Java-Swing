import javax.swing.*;
import javax.swing.border.*;
import javax.swing.table.*;
import java.awt.*;
import java.awt.event.*;
import java.sql.*;
import java.util.ArrayList;
import java.util.regex.*;

// ─── Model ───────────────────────────────────────────────────────────────────
class Account {
    private String accountNumber;
    private String name;
    private String address;
    private String phone;
    private double balance;

    public Account(String accountNumber, String name, String address, String phone, double balance) {
        this.accountNumber = accountNumber;
        this.name = name;
        this.address = address;
        this.phone = phone;
        this.balance = balance;
    }

    public String getAccountNumber() { return accountNumber; }
    public String getName()          { return name; }
    public String getAddress()       { return address; }
    public String getPhone()         { return phone; }
    public double getBalance()       { return balance; }
    public void setBalance(double b) { this.balance = b; }

    @Override
    public String toString() {
        return String.format("A/C: %s | %s | %s | %s | ৳%.2f",
                accountNumber, name, address, phone, balance);
    }
}

// ─── Custom Exceptions ────────────────────────────────────────────────────────
class ValidationException extends Exception {
    public ValidationException(String msg) { super(msg); }
}

class AccountNotFoundException extends Exception {
    public AccountNotFoundException(String msg) { super(msg); }
}

// ─── Database Helper ─────────────────────────────────────────────────────────
class DatabaseHelper {
    private static final String DB_URL = "jdbc:sqlite:banking.db";
    private Connection conn;

    public DatabaseHelper() throws SQLException {
        conn = DriverManager.getConnection(DB_URL);
        createTable();
    }

    private void createTable() throws SQLException {
        String sql = """
            CREATE TABLE IF NOT EXISTS accounts (
                account_number TEXT PRIMARY KEY,
                name           TEXT NOT NULL,
                address        TEXT NOT NULL,
                phone          TEXT NOT NULL,
                balance        REAL NOT NULL DEFAULT 0.0
            );
            CREATE TABLE IF NOT EXISTS transactions (
                id             INTEGER PRIMARY KEY AUTOINCREMENT,
                account_number TEXT NOT NULL,
                type           TEXT NOT NULL,
                amount         REAL NOT NULL,
                timestamp      DATETIME DEFAULT CURRENT_TIMESTAMP,
                FOREIGN KEY(account_number) REFERENCES accounts(account_number)
            );
            """;
        try (Statement st = conn.createStatement()) {
            for (String s : sql.split(";")) {
                if (!s.trim().isEmpty()) st.execute(s.trim());
            }
        }
    }

    public void saveAccount(Account a) throws SQLException {
        String sql = "INSERT INTO accounts(account_number,name,address,phone,balance) VALUES(?,?,?,?,?)";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, a.getAccountNumber());
            ps.setString(2, a.getName());
            ps.setString(3, a.getAddress());
            ps.setString(4, a.getPhone());
            ps.setDouble(5, a.getBalance());
            ps.executeUpdate();
        }
    }

    public void updateBalance(String acNo, double balance) throws SQLException {
        String sql = "UPDATE accounts SET balance=? WHERE account_number=?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setDouble(1, balance);
            ps.setString(2, acNo);
            ps.executeUpdate();
        }
    }

    public void logTransaction(String acNo, String type, double amount) throws SQLException {
        String sql = "INSERT INTO transactions(account_number,type,amount) VALUES(?,?,?)";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, acNo);
            ps.setString(2, type);
            ps.setDouble(3, amount);
            ps.executeUpdate();
        }
    }

    public ArrayList<Account> loadAllAccounts() throws SQLException {
        ArrayList<Account> list = new ArrayList<>();
        String sql = "SELECT * FROM accounts ORDER BY rowid DESC";
        try (Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery(sql)) {
            while (rs.next()) {
                list.add(new Account(
                        rs.getString("account_number"),
                        rs.getString("name"),
                        rs.getString("address"),
                        rs.getString("phone"),
                        rs.getDouble("balance")
                ));
            }
        }
        return list;
    }

    public ArrayList<String[]> loadTransactions(String acNo) throws SQLException {
        ArrayList<String[]> list = new ArrayList<>();
        String sql = "SELECT type,amount,timestamp FROM transactions WHERE account_number=? ORDER BY id DESC LIMIT 20";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, acNo);
            ResultSet rs = ps.executeQuery();
            while (rs.next()) {
                list.add(new String[]{
                        rs.getString("type"),
                        String.format("৳%.2f", rs.getDouble("amount")),
                        rs.getString("timestamp")
                });
            }
        }
        return list;
    }

    public boolean accountExists(String acNo) throws SQLException {
        String sql = "SELECT 1 FROM accounts WHERE account_number=?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, acNo);
            return ps.executeQuery().next();
        }
    }

    public void close() {
        try { if (conn != null) conn.close(); } catch (SQLException ignored) {}
    }
}

// ─── Validator ───────────────────────────────────────────────────────────────
class Validator {
    // A/C: 3–4 letters + 6–8 digits  e.g. ACC001234
    private static final Pattern AC_NO  = Pattern.compile("^[A-Za-z]{3,4}\\d{6,8}$");
    // Name: 2–50 letters + spaces
    private static final Pattern NAME   = Pattern.compile("^[A-Za-z\\s]{2,50}$");
    // Phone: optional + then 10-15 digits
    private static final Pattern PHONE  = Pattern.compile("^\\+?\\d{10,15}$");
    // Amount: positive decimal
    private static final Pattern AMOUNT = Pattern.compile("^\\d+(\\.\\d{1,2})?$");

    public static void validateAccountNumber(String v) throws ValidationException {
        if (v == null || v.isBlank())
            throw new ValidationException("Account number is required.");
        if (!AC_NO.matcher(v.trim()).matches())
            throw new ValidationException(
                    "Account number must be 3–4 letters followed by 6–8 digits.\nExample: ACC001234");
    }

    public static void validateName(String v) throws ValidationException {
        if (v == null || v.isBlank())
            throw new ValidationException("Name is required.");
        if (!NAME.matcher(v.trim()).matches())
            throw new ValidationException("Name must be 2–50 letters and spaces only.");
    }

    public static void validatePhone(String v) throws ValidationException {
        if (v == null || v.isBlank())
            throw new ValidationException("Phone number is required.");
        if (!PHONE.matcher(v.trim()).matches())
            throw new ValidationException(
                    "Phone must be 10–15 digits, optionally starting with '+'.\nExample: +8801712345678");
    }

    public static void validateAddress(String v) throws ValidationException {
        if (v == null || v.isBlank())
            throw new ValidationException("Address is required.");
        if (v.trim().length() < 5 || v.trim().length() > 150)
            throw new ValidationException("Address must be 5–150 characters.");
    }

    public static double validateAmount(String v) throws ValidationException {
        if (v == null || v.isBlank())
            throw new ValidationException("Amount is required.");
        if (!AMOUNT.matcher(v.trim()).matches())
            throw new ValidationException("Amount must be a positive number (e.g. 500 or 500.50).");
        double amount = Double.parseDouble(v.trim());
        if (amount <= 0)
            throw new ValidationException("Amount must be greater than zero.");
        return amount;
    }
}

// ─── Main Application ─────────────────────────────────────────────────────────
public class BankingApp extends JFrame {

    // Color palette — deep navy + gold accent
    private static final Color C_BG       = new Color(0x0D1B2A);
    private static final Color C_PANEL    = new Color(0x1B2B3A);
    private static final Color C_CARD     = new Color(0x243447);
    private static final Color C_ACCENT   = new Color(0xF5A623);
    private static final Color C_ACCENT2  = new Color(0x2ECC71);
    private static final Color C_DANGER   = new Color(0xE74C3C);
    private static final Color C_TEXT     = new Color(0xECF0F1);
    private static final Color C_SUBTEXT  = new Color(0x95A5A6);
    private static final Color C_BORDER   = new Color(0x2C3E50);
    private static final Color C_INPUT_BG = new Color(0x152233);
    private static final Color C_ROW_ALT  = new Color(0x1F3248);

    private static final Font FONT_TITLE  = new Font("Segoe UI", Font.BOLD, 22);
    private static final Font FONT_LABEL  = new Font("Segoe UI", Font.BOLD, 13);
    private static final Font FONT_INPUT  = new Font("Segoe UI", Font.PLAIN, 13);
    private static final Font FONT_BTN    = new Font("Segoe UI", Font.BOLD, 13);
    private static final Font FONT_SMALL  = new Font("Segoe UI", Font.PLAIN, 12);

    private DatabaseHelper db;
    private ArrayList<Account> accounts = new ArrayList<>();

    // Tabs
    private JTabbedPane tabs;

    // Create Account fields
    private JTextField tfAcNo, tfName, tfAddress, tfPhone, tfInitDeposit;

    // Deposit/Withdraw fields
    private JTextField tfTxAcNo, tfTxAmount;
    private JComboBox<String> cbTxType;

    // View / Search
    private JTextField tfSearch;
    private DefaultTableModel accountTableModel;
    private JTable accountTable;

    // Transaction history
    private JTextField tfHistAcNo;
    private DefaultTableModel histTableModel;
    private JTable histTable;

    // Status bar
    private JLabel statusLabel;

    public BankingApp() {
        try {
            UIManager.setLookAndFeel(UIManager.getCrossPlatformLookAndFeelClassName());
        } catch (Exception ignored) {}

        try {
            db = new DatabaseHelper();
            accounts = db.loadAllAccounts();
        } catch (SQLException e) {
            JOptionPane.showMessageDialog(null, "Database error: " + e.getMessage(),
                    "Startup Error", JOptionPane.ERROR_MESSAGE);
            System.exit(1);
        }

        setTitle("AmarBank");
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setSize(980, 680);
        setMinimumSize(new Dimension(860, 580));
        setLocationRelativeTo(null);
        getContentPane().setBackground(C_BG);
        setLayout(new BorderLayout());

        add(buildHeader(), BorderLayout.NORTH);
        add(buildTabs(),   BorderLayout.CENTER);
        add(buildStatus(), BorderLayout.SOUTH);

        addWindowListener(new WindowAdapter() {
            public void windowClosing(WindowEvent e) { if (db != null) db.close(); }
        });

        setVisible(true);
        setStatus("Welcome to AmarBank! " + accounts.size() + " account(s) loaded.", C_ACCENT2);
    }

    // ── Header ────────────────────────────────────────────────────────────────
    private JPanel buildHeader() {
        JPanel h = new JPanel(new BorderLayout());
        h.setBackground(C_PANEL);
        h.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0,0,2,0, C_ACCENT),
                BorderFactory.createEmptyBorder(12,24,12,24)
        ));

        JLabel logo = new JLabel("🏦  AmarBank");
        logo.setFont(FONT_TITLE);
        logo.setForeground(C_ACCENT);

        JLabel sub = new JLabel("Banking Management System  v1.0");
        sub.setFont(FONT_SMALL);
        sub.setForeground(C_SUBTEXT);

        JPanel left = new JPanel(new GridLayout(2,1,0,2));
        left.setOpaque(false);
        left.add(logo);
        left.add(sub);
        h.add(left, BorderLayout.WEST);

        JLabel time = new JLabel(new java.util.Date().toString());
        time.setFont(FONT_SMALL);
        time.setForeground(C_SUBTEXT);
        h.add(time, BorderLayout.EAST);
        return h;
    }

    // ── Tabs ──────────────────────────────────────────────────────────────────
    private JTabbedPane buildTabs() {
        tabs = new JTabbedPane();
        tabs.setBackground(C_BG);
        tabs.setForeground(C_TEXT);
        tabs.setFont(FONT_LABEL);

        styleTab(tabs, "  ➕  Create Account  ", buildCreateTab());
        styleTab(tabs, "  💳  Deposit / Withdraw  ", buildTransactionTab());
        styleTab(tabs, "  📋  All Accounts  ", buildViewTab());
        styleTab(tabs, "  🔍  Transaction History  ", buildHistoryTab());
        return tabs;
    }

    private void styleTab(JTabbedPane tp, String title, Component comp) {
        tp.addTab(title, comp);
    }

    // ── Create Account Tab ────────────────────────────────────────────────────
    private JPanel buildCreateTab() {
        JPanel outer = new JPanel(new GridBagLayout());
        outer.setBackground(C_BG);

        JPanel card = new JPanel(new GridBagLayout());
        card.setBackground(C_CARD);
        card.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(C_BORDER, 1),
                BorderFactory.createEmptyBorder(28,36,28,36)
        ));

        GridBagConstraints gc = new GridBagConstraints();
        gc.fill = GridBagConstraints.HORIZONTAL;
        gc.insets = new Insets(6,6,6,6);

        JLabel title = new JLabel("Open New Account");
        title.setFont(new Font("Segoe UI", Font.BOLD, 18));
        title.setForeground(C_ACCENT);
        gc.gridx=0; gc.gridy=0; gc.gridwidth=2; gc.insets=new Insets(0,0,20,0);
        card.add(title, gc);

        gc.gridwidth=1; gc.insets=new Insets(6,6,6,6);

        // Account No
        gc.gridx=0; gc.gridy=1; gc.weightx=0.3;
        card.add(mkLabel("Account Number *"), gc);
        tfAcNo = mkField("e.g. ACC001234");
        gc.gridx=1; gc.weightx=0.7;
        card.add(tfAcNo, gc);

        JLabel hint = mkSmall("Format: 3-4 letters + 6-8 digits");
        gc.gridx=1; gc.gridy=2; gc.insets=new Insets(0,6,8,6);
        card.add(hint, gc);

        gc.insets=new Insets(6,6,6,6);

        // Name
        gc.gridx=0; gc.gridy=3;
        card.add(mkLabel("Full Name *"), gc);
        tfName = mkField("Enter full name");
        gc.gridx=1; card.add(tfName, gc);

        // Address
        gc.gridx=0; gc.gridy=4;
        card.add(mkLabel("Address *"), gc);
        tfAddress = mkField("Enter address");
        gc.gridx=1; card.add(tfAddress, gc);

        // Phone
        gc.gridx=0; gc.gridy=5;
        card.add(mkLabel("Phone Number *"), gc);
        tfPhone = mkField("e.g. +8801712345678");
        gc.gridx=1; card.add(tfPhone, gc);

        JLabel phint = mkSmall("Format: optional + then 10-15 digits");
        gc.gridx=1; gc.gridy=6; gc.insets=new Insets(0,6,8,6);
        card.add(phint, gc);

        gc.insets=new Insets(6,6,6,6);

        // Initial Deposit
        gc.gridx=0; gc.gridy=7;
        card.add(mkLabel("Initial Deposit (৳) *"), gc);
        tfInitDeposit = mkField("Minimum 500");
        gc.gridx=1; card.add(tfInitDeposit, gc);

        // Button
        JButton btnCreate = mkButton("  CREATE ACCOUNT  ", C_ACCENT);
        btnCreate.addActionListener(e -> doCreateAccount());
        gc.gridx=0; gc.gridy=8; gc.gridwidth=2;
        gc.insets=new Insets(22,6,6,6);
        gc.anchor=GridBagConstraints.CENTER; gc.fill=GridBagConstraints.NONE;
        card.add(btnCreate, gc);

        outer.add(card, new GridBagConstraints());
        return outer;
    }

    // ── Transaction Tab ───────────────────────────────────────────────────────
    private JPanel buildTransactionTab() {
        JPanel outer = new JPanel(new GridBagLayout());
        outer.setBackground(C_BG);

        JPanel card = new JPanel(new GridBagLayout());
        card.setBackground(C_CARD);
        card.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(C_BORDER, 1),
                BorderFactory.createEmptyBorder(28,36,28,36)
        ));

        GridBagConstraints gc = new GridBagConstraints();
        gc.fill = GridBagConstraints.HORIZONTAL;
        gc.insets = new Insets(8,8,8,8);

        JLabel title = new JLabel("Deposit / Withdraw");
        title.setFont(new Font("Segoe UI", Font.BOLD, 18));
        title.setForeground(C_ACCENT);
        gc.gridx=0; gc.gridy=0; gc.gridwidth=2; gc.insets=new Insets(0,0,24,0);
        card.add(title, gc);

        gc.gridwidth=1; gc.insets=new Insets(8,8,8,8);

        gc.gridx=0; gc.gridy=1;
        card.add(mkLabel("Account Number *"), gc);
        tfTxAcNo = mkField("e.g. ACC001234");
        gc.gridx=1; card.add(tfTxAcNo, gc);

        gc.gridx=0; gc.gridy=2;
        card.add(mkLabel("Transaction Type *"), gc);
        cbTxType = new JComboBox<>(new String[]{"Deposit", "Withdraw"});
        cbTxType.setFont(FONT_INPUT);
        cbTxType.setBackground(C_INPUT_BG);
        cbTxType.setForeground(C_TEXT);
        gc.gridx=1; card.add(cbTxType, gc);

        gc.gridx=0; gc.gridy=3;
        card.add(mkLabel("Amount (৳) *"), gc);
        tfTxAmount = mkField("Enter amount");
        gc.gridx=1; card.add(tfTxAmount, gc);

        // Balance preview area
        JPanel preview = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        preview.setBackground(C_CARD);
        JLabel previewLbl = mkSmall("Enter account number and press Tab to see balance");
        preview.add(previewLbl);

        tfTxAcNo.addFocusListener(new FocusAdapter() {
            public void focusLost(FocusEvent e) {
                String acNo = tfTxAcNo.getText().trim();
                Account found = findInList(acNo);
                if (found != null)
                    previewLbl.setText("Current Balance: ৳" + String.format("%.2f", found.getBalance()));
                else
                    previewLbl.setText("Account not found in loaded list");
            }
        });

        gc.gridx=0; gc.gridy=4; gc.gridwidth=2; gc.insets=new Insets(0,8,12,8);
        card.add(preview, gc);

        gc.gridwidth=1; gc.insets=new Insets(8,8,8,8);

        JButton btnTx = mkButton("  SUBMIT TRANSACTION  ", C_ACCENT2);
        btnTx.addActionListener(e -> doTransaction());
        gc.gridx=0; gc.gridy=5; gc.gridwidth=2;
        gc.anchor=GridBagConstraints.CENTER; gc.fill=GridBagConstraints.NONE;
        gc.insets=new Insets(20,8,8,8);
        card.add(btnTx, gc);

        outer.add(card, new GridBagConstraints());
        return outer;
    }

    // ── View Accounts Tab ─────────────────────────────────────────────────────
    private JPanel buildViewTab() {
        JPanel p = new JPanel(new BorderLayout(0,12));
        p.setBackground(C_BG);
        p.setBorder(BorderFactory.createEmptyBorder(16,16,16,16));

        // Toolbar
        JPanel toolbar = new JPanel(new BorderLayout(8,0));
        toolbar.setBackground(C_BG);

        JLabel tlabel = new JLabel("  All Accounts");
        tlabel.setFont(FONT_LABEL);
        tlabel.setForeground(C_ACCENT);
        toolbar.add(tlabel, BorderLayout.WEST);

        JPanel searchBox = new JPanel(new BorderLayout(6,0));
        searchBox.setBackground(C_BG);
        searchBox.add(new JLabel("🔍 "), BorderLayout.WEST);
        tfSearch = mkField("Search by name, A/C, phone…");
        tfSearch.getDocument().addDocumentListener(new javax.swing.event.DocumentListener() {
            public void insertUpdate(javax.swing.event.DocumentEvent e) { filterTable(); }
            public void removeUpdate(javax.swing.event.DocumentEvent e) { filterTable(); }
            public void changedUpdate(javax.swing.event.DocumentEvent e) {}
        });
        searchBox.add(tfSearch, BorderLayout.CENTER);

        JButton btnRefresh = mkButton(" ↻ Refresh ", C_ACCENT);
        btnRefresh.addActionListener(e -> refreshTable());
        searchBox.add(btnRefresh, BorderLayout.EAST);
        toolbar.add(searchBox, BorderLayout.EAST);

        p.add(toolbar, BorderLayout.NORTH);

        // Table
        String[] cols = {"A/C Number", "Name", "Address", "Phone", "Balance (৳)"};
        accountTableModel = new DefaultTableModel(cols, 0) {
            public boolean isCellEditable(int r, int c) { return false; }
        };
        accountTable = buildTable(accountTableModel);
        loadTableData(accounts);

        JScrollPane sp = new JScrollPane(accountTable);
        sp.getViewport().setBackground(C_PANEL);
        sp.setBorder(BorderFactory.createLineBorder(C_BORDER));
        p.add(sp, BorderLayout.CENTER);

        // Summary bar
        JPanel summary = new JPanel(new FlowLayout(FlowLayout.LEFT, 16, 4));
        summary.setBackground(C_PANEL);
        JLabel sumLbl = mkSmall("Total Accounts: " + accounts.size());
        summary.add(sumLbl);
        p.add(summary, BorderLayout.SOUTH);

        return p;
    }

    // ── History Tab ───────────────────────────────────────────────────────────
    private JPanel buildHistoryTab() {
        JPanel p = new JPanel(new BorderLayout(0,12));
        p.setBackground(C_BG);
        p.setBorder(BorderFactory.createEmptyBorder(16,16,16,16));

        JPanel top = new JPanel(new BorderLayout(8,0));
        top.setBackground(C_BG);
        JLabel lbl = mkLabel("Account Number:");
        top.add(lbl, BorderLayout.WEST);
        tfHistAcNo = mkField("Enter A/C number");
        top.add(tfHistAcNo, BorderLayout.CENTER);
        JButton btn = mkButton("  Load History  ", C_ACCENT);
        btn.addActionListener(e -> loadHistory());
        top.add(btn, BorderLayout.EAST);
        p.add(top, BorderLayout.NORTH);

        String[] cols = {"Type", "Amount (৳)", "Timestamp"};
        histTableModel = new DefaultTableModel(cols, 0) {
            public boolean isCellEditable(int r, int c) { return false; }
        };
        histTable = buildTable(histTableModel);

        JScrollPane sp = new JScrollPane(histTable);
        sp.getViewport().setBackground(C_PANEL);
        sp.setBorder(BorderFactory.createLineBorder(C_BORDER));
        p.add(sp, BorderLayout.CENTER);
        return p;
    }

    // ── Status Bar ────────────────────────────────────────────────────────────
    private JPanel buildStatus() {
        JPanel bar = new JPanel(new BorderLayout());
        bar.setBackground(C_PANEL);
        bar.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(1,0,0,0, C_BORDER),
                BorderFactory.createEmptyBorder(5,16,5,16)
        ));
        statusLabel = new JLabel("Ready");
        statusLabel.setFont(FONT_SMALL);
        statusLabel.setForeground(C_SUBTEXT);
        bar.add(statusLabel, BorderLayout.WEST);

        JLabel copy = new JLabel("AmarBank © 2025  |  SQLite · Java Swing");
        copy.setFont(FONT_SMALL);
        copy.setForeground(C_SUBTEXT);
        bar.add(copy, BorderLayout.EAST);
        return bar;
    }

    // ── Business Logic ────────────────────────────────────────────────────────
    private void doCreateAccount() {
        try {
            String acNo    = tfAcNo.getText().trim();
            String name    = tfName.getText().trim();
            String address = tfAddress.getText().trim();
            String phone   = tfPhone.getText().trim();
            String amtStr  = tfInitDeposit.getText().trim();

            // Regex validations
            Validator.validateAccountNumber(acNo);
            Validator.validateName(name);
            Validator.validateAddress(address);
            Validator.validatePhone(phone);
            double amount = Validator.validateAmount(amtStr);

            if (amount < 500)
                throw new ValidationException("Initial deposit must be at least ৳500.");

            if (db.accountExists(acNo))
                throw new ValidationException("Account number '" + acNo + "' already exists.");

            Account a = new Account(acNo, name, address, phone, amount);
            db.saveAccount(a);
            db.logTransaction(acNo, "Initial Deposit", amount);
            accounts.add(0, a); // prepend to ArrayList

            clearCreateFields();
            refreshTable();
            setStatus("✅ Account " + acNo + " created for " + name + " with ৳" + String.format("%.2f", amount), C_ACCENT2);
            showSuccess("Account Created Successfully!\n\nA/C Number : " + acNo
                    + "\nName       : " + name
                    + "\nBalance    : ৳" + String.format("%.2f", amount));

        } catch (ValidationException ex) {
            setStatus("❌ Validation error: " + ex.getMessage(), C_DANGER);
            showError("Validation Error", ex.getMessage());
        } catch (SQLException ex) {
            setStatus("❌ Database error: " + ex.getMessage(), C_DANGER);
            showError("Database Error", ex.getMessage());
        }
    }

    private void doTransaction() {
        try {
            String acNo   = tfTxAcNo.getText().trim();
            String type   = (String) cbTxType.getSelectedItem();
            String amtStr = tfTxAmount.getText().trim();

            Validator.validateAccountNumber(acNo);
            double amount = Validator.validateAmount(amtStr);

            Account acc = findInList(acNo);
            if (acc == null) {
                if (!db.accountExists(acNo))
                    throw new AccountNotFoundException("Account '" + acNo + "' not found.");
                // reload from DB
                accounts = db.loadAllAccounts();
                acc = findInList(acNo);
            }

            if ("Withdraw".equals(type)) {
                if (amount > acc.getBalance())
                    throw new ValidationException(
                            String.format("Insufficient balance.\nAvailable: ৳%.2f | Requested: ৳%.2f",
                                    acc.getBalance(), amount));
                acc.setBalance(acc.getBalance() - amount);
            } else {
                acc.setBalance(acc.getBalance() + amount);
            }

            db.updateBalance(acNo, acc.getBalance());
            db.logTransaction(acNo, type, amount);

            refreshTable();
            tfTxAmount.setText("");
            String msg = String.format("%s of ৳%.2f %s on %s. New Balance: ৳%.2f",
                    type, amount, "Withdraw".equals(type) ? "debited" : "credited",
                    acNo, acc.getBalance());
            setStatus("✅ " + msg, C_ACCENT2);
            showSuccess(msg);

        } catch (ValidationException | AccountNotFoundException ex) {
            setStatus("❌ " + ex.getMessage(), C_DANGER);
            showError("Transaction Error", ex.getMessage());
        } catch (SQLException ex) {
            setStatus("❌ DB Error: " + ex.getMessage(), C_DANGER);
            showError("Database Error", ex.getMessage());
        }
    }

    private void loadHistory() {
        String acNo = tfHistAcNo.getText().trim();
        try {
            Validator.validateAccountNumber(acNo);
            ArrayList<String[]> rows = db.loadTransactions(acNo);
            histTableModel.setRowCount(0);
            if (rows.isEmpty()) {
                setStatus("No transactions found for " + acNo, C_SUBTEXT);
            } else {
                for (String[] row : rows) histTableModel.addRow(row);
                setStatus("Loaded " + rows.size() + " transaction(s) for " + acNo, C_ACCENT2);
            }
        } catch (ValidationException ex) {
            showError("Validation Error", ex.getMessage());
        } catch (SQLException ex) {
            showError("Database Error", ex.getMessage());
        }
    }

    // ── Helpers ───────────────────────────────────────────────────────────────
    private Account findInList(String acNo) {
        for (Account a : accounts)
            if (a.getAccountNumber().equalsIgnoreCase(acNo)) return a;
        return null;
    }

    private void refreshTable() {
        try {
            accounts = db.loadAllAccounts();
            loadTableData(accounts);
        } catch (SQLException e) {
            setStatus("Failed to refresh: " + e.getMessage(), C_DANGER);
        }
    }

    private void filterTable() {
        String q = tfSearch.getText().trim().toLowerCase();
        accountTableModel.setRowCount(0);
        for (Account a : accounts) {
            if (q.isEmpty()
                    || a.getAccountNumber().toLowerCase().contains(q)
                    || a.getName().toLowerCase().contains(q)
                    || a.getPhone().toLowerCase().contains(q)
                    || a.getAddress().toLowerCase().contains(q)) {
                accountTableModel.addRow(new Object[]{
                        a.getAccountNumber(), a.getName(), a.getAddress(),
                        a.getPhone(), String.format("%.2f", a.getBalance())
                });
            }
        }
    }

    private void loadTableData(ArrayList<Account> list) {
        accountTableModel.setRowCount(0);
        for (Account a : list) {
            accountTableModel.addRow(new Object[]{
                    a.getAccountNumber(), a.getName(), a.getAddress(),
                    a.getPhone(), String.format("%.2f", a.getBalance())
            });
        }
    }

    private void clearCreateFields() {
        tfAcNo.setText(""); tfName.setText("");
        tfAddress.setText(""); tfPhone.setText(""); tfInitDeposit.setText("");
    }

    private void setStatus(String msg, Color c) {
        statusLabel.setText(msg);
        statusLabel.setForeground(c);
    }

    private void showError(String title, String msg) {
        JOptionPane.showMessageDialog(this, msg, title, JOptionPane.ERROR_MESSAGE);
    }

    private void showSuccess(String msg) {
        JOptionPane.showMessageDialog(this, msg, "Success", JOptionPane.INFORMATION_MESSAGE);
    }

    // ── UI Factories ──────────────────────────────────────────────────────────
    private JLabel mkLabel(String text) {
        JLabel l = new JLabel(text);
        l.setFont(FONT_LABEL);
        l.setForeground(C_TEXT);
        return l;
    }

    private JLabel mkSmall(String text) {
        JLabel l = new JLabel(text);
        l.setFont(FONT_SMALL);
        l.setForeground(C_SUBTEXT);
        return l;
    }

    private JTextField mkField(String placeholder) {
        JTextField tf = new JTextField(22) {
            public void paintComponent(Graphics g) {
                super.paintComponent(g);
                if (getText().isEmpty()) {
                    Graphics2D g2 = (Graphics2D) g;
                    g2.setColor(C_SUBTEXT);
                    g2.setFont(getFont().deriveFont(Font.ITALIC));
                    Insets ins = getInsets();
                    g2.drawString(placeholder, ins.left + 2,
                            getHeight() / 2 + g2.getFontMetrics().getAscent() / 2 - 2);
                }
            }
        };
        tf.setFont(FONT_INPUT);
        tf.setBackground(C_INPUT_BG);
        tf.setForeground(C_TEXT);
        tf.setCaretColor(C_ACCENT);
        tf.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(C_BORDER, 1),
                BorderFactory.createEmptyBorder(6,10,6,10)
        ));
        return tf;
    }

    private JButton mkButton(String text, Color accent) {
        JButton btn = new JButton(text) {
            public void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g;
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                if (getModel().isPressed())
                    g2.setColor(accent.darker());
                else if (getModel().isRollover())
                    g2.setColor(accent.brighter());
                else
                    g2.setColor(accent);
                g2.fillRoundRect(0, 0, getWidth(), getHeight(), 8, 8);
                g2.setColor(C_BG);
                g2.setFont(getFont());
                FontMetrics fm = g2.getFontMetrics();
                int x = (getWidth() - fm.stringWidth(getText())) / 2;
                int y = (getHeight() + fm.getAscent() - fm.getDescent()) / 2;
                g2.drawString(getText(), x, y);
            }
        };
        btn.setFont(FONT_BTN);
        btn.setPreferredSize(new Dimension(200, 38));
        btn.setContentAreaFilled(false);
        btn.setBorderPainted(false);
        btn.setFocusPainted(false);
        btn.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        return btn;
    }

    private JTable buildTable(DefaultTableModel model) {
        JTable table = new JTable(model) {
            public Component prepareRenderer(TableCellRenderer r, int row, int col) {
                Component c = super.prepareRenderer(r, row, col);
                c.setBackground(isRowSelected(row) ? C_ACCENT.darker()
                        : row % 2 == 0 ? C_PANEL : C_ROW_ALT);
                c.setForeground(isRowSelected(row) ? Color.WHITE : C_TEXT);
                return c;
            }
        };
        table.setFont(FONT_INPUT);
        table.setRowHeight(30);
        table.setShowGrid(false);
        table.setIntercellSpacing(new Dimension(0, 0));
        table.setBackground(C_PANEL);
        table.setForeground(C_TEXT);
        table.setSelectionBackground(C_ACCENT.darker());
        table.setSelectionForeground(Color.WHITE);
        table.getTableHeader().setFont(FONT_LABEL);
        table.getTableHeader().setBackground(C_CARD);
        table.getTableHeader().setForeground(C_ACCENT);
        table.getTableHeader().setBorder(BorderFactory.createMatteBorder(0,0,2,0,C_ACCENT));
        return table;
    }

    // ── Entry Point ───────────────────────────────────────────────────────────
    public static void main(String[] args) {
        System.setProperty("org.sqlite.lib.path", "/usr/lib/x86_64-linux-gnu/");
        SwingUtilities.invokeLater(BankingApp::new);
    }
}
