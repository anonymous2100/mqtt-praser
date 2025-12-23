package com.mqttpraser.util;

import javax.swing.*;
import javax.swing.Timer;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.geom.AffineTransform;
import java.io.*;
import java.util.*;
import java.util.List;

public class RotatableDecisionWheel extends JFrame {

    private JTextArea optionInput;
    private WheelPanel wheelPanel;
    private JButton startButton;
    private JButton saveButton;
    private JButton loadButton;
    private JLabel resultLabel;

    // 动画相关
    private Timer spinTimer;
    private final int DURATION = 3000; // 动画总时长 (3秒)
    private long startTime;
    private float totalRotationAngle; // 总共需要旋转的角度 (用于减速)
    private float currentRotationAngle = 0; // 当前旋转角度

    private int finalIndex = -1; // 最终选中的索引

    // 选项数据结构
    private static class WeightedOption {
        String name;
        int weight;

        public WeightedOption(String name, int weight) {
            this.name = name;
            this.weight = weight;
        }

        @Override
        public String toString() {
            return name + " (" + weight + ")";
        }
    }

    public RotatableDecisionWheel() {
        // --- UI 风格适配 (Windows Look and Feel) ---
        try {
            UIManager.setLookAndFeel("com.sun.java.swing.plaf.windows.WindowsLookAndFeel");
        } catch (Exception e) {
            System.err.println("无法加载 Windows Look and Feel，使用默认风格。");
        }

        // --- 窗口设置 ---
        setTitle("命运转盘 (Decision Wheel)");
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setLayout(new BorderLayout(15, 15));

        // --- 1. 输入和控制面板 (Control Panel) ---
        JPanel controlPanel = new JPanel(new BorderLayout(5, 5));
        controlPanel.setBorder(BorderFactory.createTitledBorder("输入选项 (格式: 名称,权重, 每行一个)"));

        optionInput = new JTextArea("吃披萨,5\n吃面条,1\n吃寿司,2\n吃沙拉,4", 10, 25);
        controlPanel.add(new JScrollPane(optionInput), BorderLayout.CENTER);

        // 按钮组
        JPanel buttonPanel = new JPanel(new GridLayout(3, 1, 5, 5));
        startButton = new JButton("开始转动");
        saveButton = new JButton("保存选项");
        loadButton = new JButton("加载选项");

        startButton.addActionListener(new SpinButtonListener());
        saveButton.addActionListener(new SaveLoadButtonListener(true));
        loadButton.addActionListener(new SaveLoadButtonListener(false));

        buttonPanel.add(startButton);
        buttonPanel.add(saveButton);
        buttonPanel.add(loadButton);

        controlPanel.add(buttonPanel, BorderLayout.EAST);

        // 结果标签
        resultLabel = new JLabel("结果：等待开始...", SwingConstants.CENTER);
        resultLabel.setFont(new Font("Microsoft YaHei", Font.BOLD, 18));

        JPanel westPanel = new JPanel(new BorderLayout(0, 10));
        westPanel.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 0));
        westPanel.add(controlPanel, BorderLayout.NORTH);
        westPanel.add(resultLabel, BorderLayout.SOUTH);

        add(westPanel, BorderLayout.WEST);

        // --- 2. 转盘面板 (直接使用 WheelPanel) ---

        // 使用一个普通的 JPanel 作为容器，保持简洁
        JPanel centerContainer = new JPanel(new BorderLayout());
        centerContainer.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));
        wheelPanel = new WheelPanel();
        wheelPanel.setPreferredSize(new Dimension(520, 520));
        centerContainer.add(wheelPanel, BorderLayout.CENTER);

        add(centerContainer, BorderLayout.CENTER);

        pack();
        setLocationRelativeTo(null);
    }

    // --- 实用方法 (保持不变) ---
    private List<WeightedOption> getOptions() {
        String text = optionInput.getText().trim();
        List<WeightedOption> options = new ArrayList<>();

        for (String line : text.split("\\r?\\n")) {
            line = line.trim();
            if (line.isEmpty()) continue;

            String[] parts = line.split(",", 2);
            if (parts.length == 2) {
                String name = parts[0].trim();
                try {
                    int weight = Integer.parseInt(parts[1].trim());
                    if (weight > 0) {
                        options.add(new WeightedOption(name, weight));
                    }
                } catch (NumberFormatException ignored) {
                }
            } else if (parts.length == 1 && !parts[0].isEmpty()) {
                options.add(new WeightedOption(parts[0].trim(), 1));
            }
        }
        return options;
    }

    private int weightedRandomSelection(List<WeightedOption> options) {
        int totalWeight = options.stream().mapToInt(o -> o.weight).sum();
        if (totalWeight == 0) return -1;

        Random rand = new Random();
        int randomValue = rand.nextInt(totalWeight);

        int currentWeight = 0;
        for (int i = 0; i < options.size(); i++) {
            currentWeight += options.get(i).weight;
            if (randomValue < currentWeight) {
                return i;
            }
        }
        return -1;
    }

    /**
     * 计算最终停止的角度。
     * 目标: 将选中的扇区中心旋转到转盘固定顶部 (90度方向)。
     * * **重要**：如果指针位于圆心并随转盘旋转，那么圆盘外围需要有一个固定的标记来指示结果。
     * 为了简化，我们使用圆盘 **顶部中心** (90度方向) 作为固定标记。
     */
    private float calculateStopAngle(int finalIndex, int optionCount) {
        float anglePerOption = 360.0f / optionCount;
        // 扇区中心角 (Swing 0度在右侧，逆时针增大)
        float centerAngle = finalIndex * anglePerOption + anglePerOption / 2.0f;

        // 目标旋转角度 = 90度 - 扇区中心角
        // 加上 360*5 确保转盘至少转 5 圈，增加动画效果
        float targetAngle = 90.0f - centerAngle + 360.0f * 5;

        // 确保角度是正值
        while (targetAngle < 0) {
            targetAngle += 360;
        }
        return targetAngle;
    }

    // --- 内部类：转盘绘制面板 (包含圆心指针并旋转) ---
    private class WheelPanel extends JPanel {

        private List<WeightedOption> options = new ArrayList<>();
        private final Color[] COLORS = {
            new Color(255, 99, 71),   // 番茄红
            new Color(60, 179, 113),  // 海洋绿
            new Color(255, 215, 0),   // 金色
            new Color(100, 149, 237)  // 矢车菊蓝
        };

        public WheelPanel() {
            // 保持不透明，因为这是唯一的绘图组件
            setOpaque(true);
            setBackground(UIManager.getColor("Panel.background")); // 使用系统背景色
            setOptions(getOptions());
        }

        public void setOptions(List<WeightedOption> options) {
            this.options = options;
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D g2d = (Graphics2D) g;
            g2d.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

            int width = getWidth();
            int height = getHeight();
            int diameter = Math.min(width, height) - 40;
            int x = (width - diameter) / 2;
            int y = (height - diameter) / 2;
            int radius = diameter / 2;

            if (options.isEmpty()) {
                // ... (绘制空圆盘逻辑) ...
                return;
            }

            // --- 核心旋转变换 (应用于扇区和文字) ---
            AffineTransform originalTransform = g2d.getTransform();

            g2d.translate(width / 2, height / 2);
            g2d.rotate(Math.toRadians(currentRotationAngle));
            g2d.translate(-width / 2, -height / 2);

            // --- 绘制扇形和文字 (这部分逻辑保持不变) ---
            int optionCount = options.size();
            double anglePerOption = 360.0 / optionCount;

            for (int i = 0; i < optionCount; i++) {
                // ... (绘制扇形和文字的逻辑) ...
                Color fillColor = COLORS[i % COLORS.length];
                g2d.setColor(fillColor);

                int startAngle = (int) (i * anglePerOption);
                int arcAngle = (int) anglePerOption;
                g2d.fillArc(x, y, diameter, diameter, startAngle, arcAngle);
                g2d.setColor(Color.BLACK);
                g2d.setStroke(new BasicStroke(1));
                g2d.drawArc(x, y, diameter, diameter, startAngle, arcAngle);

                // --- 绘制选项文字 (名称 + 权重) ---
                String optionText = options.get(i).toString();
                double textAngleRad = Math.toRadians(startAngle + arcAngle / 2.0);

                int textX = (int) (x + radius + radius * 0.65 * Math.cos(textAngleRad));
                int textY = (int) (y + radius - radius * 0.65 * Math.sin(textAngleRad));

                // 局部旋转文字
                g2d.setFont(new Font("Microsoft YaHei", Font.BOLD, 14));
                AffineTransform textTransform = g2d.getTransform();
                g2d.translate(textX, textY);
                double rotationAngle = -(startAngle + arcAngle / 2.0 + 90);
                g2d.rotate(Math.toRadians(rotationAngle));

                FontMetrics fm = g2d.getFontMetrics();
                int textWidth = fm.stringWidth(optionText);

                g2d.setColor(Color.BLACK);
                g2d.drawString(optionText, -textWidth / 2, fm.getHeight() / 4);
                g2d.setTransform(textTransform);
            }

            // --- 绘制随圆盘旋转的指针 (在所有扇区之上) ---

            int centerSize = 40;
            // 绘制指针
            int pointerLength = radius - 5; // 指针延伸到几乎圆盘边缘
            int pointerWidth = 12; // 增加宽度，使其更明显

            g2d.setColor(new Color(255, 69, 0)); // 亮橙色/深红
            g2d.setStroke(new BasicStroke(2));

            // 圆心指针的形状 (一个指向 90 度方向的矩形，即转盘中心延长线)
            // 从圆心开始绘制，高度为 pointerLength
            g2d.fillRect(width / 2 - pointerWidth / 2, height / 2 - pointerLength, pointerWidth, pointerLength);

            // 绘制中心圆 (覆盖指针根部)
            g2d.setColor(Color.WHITE);
            g2d.fillOval(width / 2 - centerSize / 2, height / 2 - centerSize / 2, centerSize, centerSize);
            g2d.setColor(Color.DARK_GRAY);
            g2d.drawOval(width / 2 - centerSize / 2, height / 2 - centerSize / 2, centerSize, centerSize);

            // --- 恢复Graphics状态 ---
            g2d.setTransform(originalTransform);

            // --- 绘制固定指示标记 (不旋转) ---

            // 绘制一个固定的小圆点在圆盘下方作为结果指示 (此标记固定不动)
            g2d.setColor(Color.BLACK);
            g2d.fillOval(width / 2 - 8, y + diameter + 5, 16, 16);
        }
    }

    // --- 内部类：开始转动按钮监听器 (保持不变) ---
    private class SpinButtonListener implements ActionListener {
        @Override
        public void actionPerformed(ActionEvent e) {

            if (spinTimer != null && spinTimer.isRunning()) {
                return;
            }

            List<WeightedOption> options = getOptions();
            if (options.isEmpty()) {
                resultLabel.setText("结果：请输入至少一个有效的选项和权重！");
                return;
            }

            wheelPanel.setOptions(options);
            startButton.setEnabled(false);
            saveButton.setEnabled(false);
            loadButton.setEnabled(false);
            resultLabel.setText("结果：转动中...");

            finalIndex = weightedRandomSelection(options);
            if (finalIndex == -1) {
                resultLabel.setText("结果：无法计算加权结果。");
                startButton.setEnabled(true);
                saveButton.setEnabled(true);
                loadButton.setEnabled(true);
                return;
            }

            totalRotationAngle = calculateStopAngle(finalIndex, options.size());

            startTime = System.currentTimeMillis();
            spinTimer = new Timer(16, new AnimationListener(options.get(finalIndex).name));
            spinTimer.start();
        }
    }

    // --- 内部类：动画计时器监听器 (保持不变) ---
    private class AnimationListener implements ActionListener {

        private final String finalOptionName;

        public AnimationListener(String finalOptionName) {
            this.finalOptionName = finalOptionName;
        }

        @Override
        public void actionPerformed(ActionEvent e) {
            long elapsedTime = System.currentTimeMillis() - startTime;

            if (elapsedTime < DURATION) {
                float timeRatio = (float) elapsedTime / DURATION;
                float easedRatio = 1 - (1 - timeRatio) * (1 - timeRatio);

                currentRotationAngle = totalRotationAngle * easedRatio;
                wheelPanel.repaint();

            } else {
                spinTimer.stop();

                currentRotationAngle = totalRotationAngle;
                wheelPanel.repaint();

                resultLabel.setText("<html>**结果：<span style='color:red;'>" + finalOptionName + "</span>**</html>");
                startButton.setEnabled(true);
                saveButton.setEnabled(true);
                loadButton.setEnabled(true);

                currentRotationAngle %= 360;
            }
        }
    }

    // --- 内部类：保存/加载按钮监听器 (保持不变) ---
    private class SaveLoadButtonListener implements ActionListener {
        private final boolean isSave;

        public SaveLoadButtonListener(boolean isSave) {
            this.isSave = isSave;
        }

        @Override
        public void actionPerformed(ActionEvent e) {
            JFileChooser fileChooser = new JFileChooser();
            fileChooser.setDialogTitle(isSave ? "保存选项到文件" : "从文件加载选项");

            int userSelection = isSave ? fileChooser.showSaveDialog(RotatableDecisionWheel.this)
                : fileChooser.showOpenDialog(RotatableDecisionWheel.this);

            if (userSelection == JFileChooser.APPROVE_OPTION) {
                File fileToProcess = fileChooser.getSelectedFile();

                if (isSave) {
                    // ... (保存逻辑) ...
                    try (BufferedWriter writer = new BufferedWriter(new FileWriter(fileToProcess))) {
                        writer.write(optionInput.getText());
                        JOptionPane.showMessageDialog(RotatableDecisionWheel.this, "选项已成功保存！",
                            "保存成功", JOptionPane.INFORMATION_MESSAGE);
                    } catch (IOException ex) {
                        JOptionPane.showMessageDialog(RotatableDecisionWheel.this, "保存失败: " + ex.getMessage(),
                            "错误", JOptionPane.ERROR_MESSAGE);
                    }
                } else {
                    // ... (加载逻辑) ...
                    try (BufferedReader reader = new BufferedReader(new FileReader(fileToProcess))) {
                        String line;
                        StringBuilder content = new StringBuilder();
                        while ((line = reader.readLine()) != null) {
                            content.append(line).append("\n");
                        }
                        optionInput.setText(content.toString().trim());

                        List<WeightedOption> options = getOptions();
                        wheelPanel.setOptions(options);

                        JOptionPane.showMessageDialog(RotatableDecisionWheel.this, "选项已成功加载！",
                            "加载成功", JOptionPane.INFORMATION_MESSAGE);
                    } catch (IOException ex) {
                        JOptionPane.showMessageDialog(RotatableDecisionWheel.this, "加载失败: " + ex.getMessage(),
                            "错误", JOptionPane.ERROR_MESSAGE);
                    }
                }
            }
        }
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            new RotatableDecisionWheel().setVisible(true);
        });
    }
}
