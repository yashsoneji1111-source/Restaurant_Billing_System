import java.awt.*;
import java.sql.*;
import java.util.HashMap;
import java.util.Map;
import javax.swing.*;
import javax.swing.table.DefaultTableModel;

class RestaurantBillingSystem {
    private JFrame frame;
    private JTable menuTable;
    private DefaultTableModel menuModel;
    private Connection conn;
    private JTabbedPane billTabs;

    private static class BillContext {
        String customerName;
        Integer customerId;
        DefaultTableModel model;
        JTable table;
    }
    private final Map<Component, BillContext> tabCtx = new HashMap<>();

    private static final String URL = "jdbc:mysql://localhost:3306/billing_system?useSSL=false&allowPublicKeyRetrieval=true";
    private static final String USER = "root";
    private static final String PASS = "";

    public RestaurantBillingSystem() {
        connectDB();
        initUI();
        loadMenuItems();
    }

    private void connectDB() {
        try {
            DriverManager.registerDriver(new com.mysql.cj.jdbc.Driver());
            conn = DriverManager.getConnection(URL, USER, PASS);
            System.out.println("Database connected successfully!");
        } catch (Exception e) {
            System.err.println("DB Connection Failed: " + e.getMessage());
            e.printStackTrace();  // This will show the full error
            JOptionPane.showMessageDialog(null, "DB Connection Failed: " + e.getMessage());
        }
}

    private void initUI() {
        frame = new JFrame("Restaurant Billing System (Admin)");
        frame.setSize(900, 600);
        frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        frame.setLayout(new BorderLayout());

        menuModel = new DefaultTableModel(new String[]{"ID", "Item", "Price"}, 0) {
            public boolean isCellEditable(int r, int c) { return false; }
        };
        menuTable = new JTable(menuModel);
        JScrollPane menuScroll = new JScrollPane(menuTable);
        menuScroll.setBorder(BorderFactory.createTitledBorder("Menu Items"));

        billTabs = new JTabbedPane();
        addNewBillTab(true);

        JPanel buttonPanel = new JPanel(new GridLayout(2, 4, 5, 5));
        JButton addMenuBtn = new JButton("Add Menu Item");
        JButton editMenuBtn = new JButton("Edit Menu Item");
        JButton deleteMenuBtn = new JButton("Delete Menu Item");
        JButton addToBillBtn = new JButton("Add To Bill");
        JButton removeFromBillBtn = new JButton("Remove From Bill");
        JButton calcBillBtn = new JButton("Calculate Bill");
        JButton closeBillBtn = new JButton("Close Bill");
        JButton newBillBtn = new JButton("New Bill");

        buttonPanel.add(addMenuBtn);
        buttonPanel.add(editMenuBtn);
        buttonPanel.add(deleteMenuBtn);
        buttonPanel.add(addToBillBtn);
        buttonPanel.add(removeFromBillBtn);
        buttonPanel.add(calcBillBtn);
        buttonPanel.add(closeBillBtn);
        buttonPanel.add(newBillBtn);

        JSplitPane splitPane = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, menuScroll, billTabs);
        splitPane.setDividerLocation(400);
        frame.add(splitPane, BorderLayout.CENTER);
        frame.add(buttonPanel, BorderLayout.SOUTH);

        addMenuBtn.addActionListener(e -> addMenuItem());
        editMenuBtn.addActionListener(e -> editMenuItem());
        deleteMenuBtn.addActionListener(e -> deleteMenuItem());
        addToBillBtn.addActionListener(e -> addToBill());
        removeFromBillBtn.addActionListener(e -> removeFromBill());
        calcBillBtn.addActionListener(e -> calculateBill());
        closeBillBtn.addActionListener(e -> closeBill());
        newBillBtn.addActionListener(e -> addNewBillTab(true));

        frame.setVisible(true);
    }

    private Integer ensureCustomer(String name) throws SQLException {
        if (name == null) return null;
        String n = name.trim();
        if (n.isEmpty()) return null;

        try (PreparedStatement ps = conn.prepareStatement("SELECT customer_id FROM customers WHERE name=?")) {
            ps.setString(1, n);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return rs.getInt(1);
            }
        }

        try (PreparedStatement ins = conn.prepareStatement(
                "INSERT INTO customers(name) VALUES(?)", Statement.RETURN_GENERATED_KEYS)) {
            ins.setString(1, n);
            ins.executeUpdate();
            try (ResultSet keys = ins.getGeneratedKeys()) {
                if (keys.next()) return keys.getInt(1);
            }
        }
        return null;
    }

    private void loadMenuItems() {
        try (Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery("SELECT item_id, item_name, price FROM items ORDER BY item_name")) {
            menuModel.setRowCount(0);
            while (rs.next()) {
                menuModel.addRow(new Object[]{
                        rs.getInt("item_id"),
                        rs.getString("item_name"),
                        rs.getDouble("price")
                });
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private void addNewBillTab(boolean promptCustomer) {
        String customerName = "Customer " + (billTabs.getTabCount() + 1);
        Integer customerId = null;

        if (promptCustomer) {
            String input = JOptionPane.showInputDialog(frame, "Enter Customer Name:", customerName);
            if (input != null && !input.trim().isEmpty()) {
                customerName = input.trim();
            }
            try {
                customerId = ensureCustomer(customerName);
            } catch (SQLException ex) {
                JOptionPane.showMessageDialog(frame, "Customer lookup/create failed: " + ex.getMessage());
            }
        }

        DefaultTableModel billModel = new DefaultTableModel(new String[]{"Item", "Price", "Qty", "Total"}, 0) {
            public boolean isCellEditable(int r, int c) { return false; }
        };
        JTable billTable = new JTable(billModel);
        JScrollPane billScroll = new JScrollPane(billTable);
        billScroll.setBorder(BorderFactory.createTitledBorder("Customer Bill"));

        BillContext ctx = new BillContext();
        ctx.customerName = customerName;
        ctx.customerId = customerId;
        ctx.model = billModel;
        ctx.table = billTable;
        tabCtx.put(billScroll, ctx);

        billTabs.addTab(customerName, billScroll);
        billTabs.setSelectedComponent(billScroll);
    }

    private BillContext currentCtx() {
        Component comp = billTabs.getSelectedComponent();
        return tabCtx.get(comp);
    }

    private DefaultTableModel getCurrentBillModel() {
        BillContext ctx = currentCtx();
        return (ctx == null) ? null : ctx.model;
    }

    private void addMenuItem() {
        String name = JOptionPane.showInputDialog("Enter Item Name:");
        String priceStr = JOptionPane.showInputDialog("Enter Item Price:");
        if (name != null && priceStr != null) {
            try {
                double price = Double.parseDouble(priceStr);
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO items(item_name, price) VALUES (?, ?)")) {
                    ps.setString(1, name.trim());
                    ps.setDouble(2, price);
                    ps.executeUpdate();
                }
                loadMenuItems();
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(frame, "Error: " + ex.getMessage());
            }
        }
    }

    private void editMenuItem() {
        int row = menuTable.getSelectedRow();
        if (row >= 0) {
            int id = (int) menuModel.getValueAt(row, 0);
            String newName = JOptionPane.showInputDialog("Enter New Name:", menuModel.getValueAt(row, 1));
            String newPriceStr = JOptionPane.showInputDialog("Enter New Price:", menuModel.getValueAt(row, 2));

            try {
                double newPrice = Double.parseDouble(newPriceStr);
                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE items SET item_name=?, price=? WHERE item_id=?")) {
                    ps.setString(1, newName.trim());
                    ps.setDouble(2, newPrice);
                    ps.setInt(3, id);
                    ps.executeUpdate();
                }
                loadMenuItems();
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(frame, "Error: " + ex.getMessage());
            }
        }
    }

    private void deleteMenuItem() {
        int row = menuTable.getSelectedRow();
        if (row >= 0) {
            int id = (int) menuModel.getValueAt(row, 0);
            try (PreparedStatement ps = conn.prepareStatement("DELETE FROM items WHERE item_id=?")) {
                ps.setInt(1, id);
                ps.executeUpdate();
                loadMenuItems();
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(frame, "Error: " + ex.getMessage());
            }
        }
    }

    private void addToBill() {
        BillContext ctx = currentCtx();
        if (ctx == null) { JOptionPane.showMessageDialog(frame, "No bill selected"); return; }

        int row = menuTable.getSelectedRow();
        if (row >= 0) {
            String item = (String) menuModel.getValueAt(row, 1);
            double price = ((Number) menuModel.getValueAt(row, 2)).doubleValue();
            String qtyStr = JOptionPane.showInputDialog("Enter Quantity:", "1");
            try {
                int qty = Integer.parseInt(qtyStr);
                if (qty <= 0) throw new NumberFormatException();
                double total = qty * price;
                ctx.model.addRow(new Object[]{item, price, qty, total});
            } catch (NumberFormatException e) {
                JOptionPane.showMessageDialog(frame, "Invalid Quantity");
            }
        } else {
            JOptionPane.showMessageDialog(frame, "Select an item from the menu first.");
        }
    }

    private void removeFromBill() {
        BillContext ctx = currentCtx();
        if (ctx == null) return;
        int row = ctx.table.getSelectedRow();
        if (row >= 0) ctx.model.removeRow(row);
    }

    private void calculateBill() {
        BillContext ctx = currentCtx();
        if (ctx == null) return;
        double sum = 0.0;
        for (int i = 0; i < ctx.model.getRowCount(); i++) {
            sum += ((Number) ctx.model.getValueAt(i, 3)).doubleValue();
        }
        JOptionPane.showMessageDialog(frame, "Total Bill: ₹" + String.format("%.2f", sum));
    }

    private void closeBill() {
        Component comp = billTabs.getSelectedComponent();
        BillContext ctx = tabCtx.get(comp);
        if (ctx == null) return;

        double total = 0.0;
        for (int i = 0; i < ctx.model.getRowCount(); i++) {
            total += ((Number) ctx.model.getValueAt(i, 3)).doubleValue();
        }

        int confirm = JOptionPane.showConfirmDialog(frame,
                "Close and save this bill for \"" + ctx.customerName + "\"?\nTotal: ₹" + String.format("%.2f", total),
                "Confirm Close", JOptionPane.YES_NO_OPTION);
        if (confirm != JOptionPane.YES_OPTION) return;

        try {
            conn.setAutoCommit(false);

            if (ctx.customerId == null) {
                ctx.customerId = ensureCustomer(ctx.customerName);
            }

            int billId;
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO bills(customer_id, customer_name, total) VALUES(?,?,?)",
                    Statement.RETURN_GENERATED_KEYS)) {
                if (ctx.customerId == null) ps.setNull(1, Types.INTEGER); else ps.setInt(1, ctx.customerId);
                ps.setString(2, ctx.customerName);
                ps.setDouble(3, total);
                ps.executeUpdate();
                try (ResultSet keys = ps.getGeneratedKeys()) {
                    if (!keys.next()) throw new SQLException("Failed to get bill_id");
                    billId = keys.getInt(1);
                }
            }

            try (PreparedStatement ins = conn.prepareStatement(
                    "INSERT INTO bill_items(bill_id, item_name, unit_price, qty, line_total) VALUES(?,?,?,?,?)")) {
                for (int i = 0; i < ctx.model.getRowCount(); i++) {
                    String name = ctx.model.getValueAt(i, 0).toString();
                    double unit = ((Number) ctx.model.getValueAt(i, 1)).doubleValue();
                    int qty = ((Number) ctx.model.getValueAt(i, 2)).intValue();
                    double line = ((Number) ctx.model.getValueAt(i, 3)).doubleValue();
                    ins.setInt(1, billId);
                    ins.setString(2, name);
                    ins.setDouble(3, unit);
                    ins.setInt(4, qty);
                    ins.setDouble(5, line);
                    ins.addBatch();
                }
                ins.executeBatch();
            }

            conn.commit();
            conn.setAutoCommit(true);

            int index = billTabs.getSelectedIndex();
            billTabs.remove(index);
            tabCtx.remove(comp);

            if (billTabs.getTabCount() == 0) {
                addNewBillTab(false);
            }

            JOptionPane.showMessageDialog(frame, "Bill Closed & Saved!");
        } catch (Exception ex) {
            try { conn.rollback(); } catch (Exception ignore) {}
            JOptionPane.showMessageDialog(frame, "Error saving bill: " + ex.getMessage());
        } finally {
            try { conn.setAutoCommit(true); } catch (Exception ignore) {}
        }
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(RestaurantBillingSystem::new);
    }
}