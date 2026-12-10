import { defineConfig } from "vitest/config";

export default defineConfig({
  test: {
    environment: "jsdom",
    include: ["test/**/*.test.{js,jsx}"],
    coverage: {
      provider: "v8",
      reporter: ["text", "html", "json-summary"],
      reportsDirectory: "./coverage",
      include: [
        "src/config.js",
        "src/utils/**/*.js",
        "src/services/attendanceAPI.js",
        "src/services/authService.js",
        "src/services/customerOrder.js",
        "src/services/notificationService.js",
        "src/services/paymentAPI.js",
        "src/services/PaymentService.js",
        "src/services/reservationAPI.js",
      ],
    },
  },
});
