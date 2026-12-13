import axios from "axios";

import { BACKEND_URL } from "../config";
import { isOffTable } from "../utils/reservation";
const API_BASE_URL =
  BACKEND_URL;

const paymentAPI = axios.create({
  baseURL: API_BASE_URL,
  headers: {
    "Content-Type": "application/json",
  },
  timeout: 15000,
});

paymentAPI.interceptors.request.use(
  (config) => {
    const token = localStorage.getItem("accessToken");
    if (token) {
      config.headers.Authorization = `Bearer ${token}`;
    }
    return config;
  },
  (error) => Promise.reject(error)
);

const handleApiError = (error) => {
  if (error.response) {
    console.error("API Error Response:", error.response.data);
    return error.response.data;
  } else if (error.request) {
    console.error("API Request Error:", error.request);
    return { success: false, message: "Máy chủ không phản hồi" };
  } else {
    console.error("API Error:", error.message);
    return { success: false, message: error.message };
  }
};

export const tableCashOrders = (orders = []) =>
  orders.filter(
    (order) =>
      order.paymentStatus?.toUpperCase() === "UNPAID" &&
      !isOffTable(order)
  );

export const cashAmountDue = (order) =>
  Math.max(0, (Number(order.totalAmount) || 0) - (Number(order.discount) || 0));

export const settleTableCash = async (tableNumber, orderIds) => {
  await paymentAPI.post(`/api/payment/tables/${tableNumber}/cash`, orderIds);
};

export const confirmPayment = async (orderId) => {
  try {
    if (!orderId) {
      throw new Error("Mã đơn hàng không hợp lệ");
    }
    console.log("Confirming payment for orderId:", orderId);
    const response = await paymentAPI.post("/api/payment/confirm", { orderId });
    return response.data;
  } catch (error) {
    return handleApiError(error);
  }
};

export const getPaymentStatus = async (orderId) => {
  try {
    if (!orderId) {
      throw new Error("Mã đơn hàng không hợp lệ");
    }
    const response = await paymentAPI.get(`/api/payment/payment/status/${orderId}`);
    return response.data;
  } catch (error) {
    return handleApiError(error);
  }
};
