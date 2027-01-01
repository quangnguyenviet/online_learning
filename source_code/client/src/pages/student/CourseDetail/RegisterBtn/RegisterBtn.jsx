import { useEffect, useRef, useState } from "react";
import SePayApi from "@/service/apis/SePayApi";
import RegisterApi from "@/service/apis/RegisterApi";
import styles from "./RegisterBtn.module.scss";

const POLL_INTERVAL_MS = 3000;

export default function RegisterBtn(props) {
    const [loading, setLoading] = useState(false);
    const [isRegistered, setIsRegistered] = useState(false); // state kiểm tra đăng ký
    const [orderError, setOrderError] = useState("");
    const [creatingOrder, setCreatingOrder] = useState(false);
    const [order, setOrder] = useState(null); // { orderCode, qrUrl, amount }
    const pollRef = useRef(null);

    const { course } = props;

    const stopPolling = () => {
        if (pollRef.current) {
            clearInterval(pollRef.current);
            pollRef.current = null;
        }
    };

    const startPolling = (orderCode) => {
        stopPolling();
        pollRef.current = setInterval(async () => {
            try {
                const { data } = await SePayApi.getStatus(orderCode);
                if (data?.status === "PAID") {
                    stopPolling();
                    setOrder(null);
                    setIsRegistered(true);
                }
            } catch (error) {
                console.error("Error polling SePay order status:", error);
            }
        }, POLL_INTERVAL_MS);
    };

    const createSePayOrder = async () => {
        if (!course?.id || creatingOrder) return;

        setOrderError("");
        setCreatingOrder(true);
        try {
            const { data } = await SePayApi.createOrder(course.id);
            if (!data?.qrUrl) {
                throw new Error("Không nhận được mã QR thanh toán từ SePay.");
            }
            setOrder(data);
            startPolling(data.orderCode);
        } catch (error) {
            console.error("Error creating SePay order:", error);
            if (error?.response?.status === 401 || error?.response?.status === 403) {
                setOrderError("Bạn cần đăng nhập để đăng ký khóa học.");
            } else {
                setOrderError(
                    error?.response?.data?.message ||
                    "Không thể tạo đơn thanh toán. Vui lòng thử lại sau."
                );
            }
        } finally {
            setCreatingOrder(false);
        }
    };

    const cancelOrder = () => {
        stopPolling();
        setOrder(null);
    };

    const checkRegister = async () => {
        try {
            const { data } = await RegisterApi.isRegistered(course.id);
            console.log("Registration check data:", data);
            if (data){
                setIsRegistered(true);
            }

        } catch (error) {
            console.error("Error checking registration:", error);
            return false;
        }
    };

    useEffect(() => {
        if (!course?.id) return;
        checkRegister();

    }, [course?.id]);

    useEffect(() => {
        return () => stopPolling();
    }, []);

    return (
        <>
            {loading ? (
                <h1>Loading...</h1>
            ) : (
                <div className={styles.actions}>
                    {isRegistered ? (
                        <button className={`${styles.button} ${styles.secondary}`}>Go to Course</button>
                    ) : order ? (
                        <div className={styles.qrBox}>
                            <p className={styles.qrHint}>
                                Quét mã QR bằng app ngân hàng để chuyển khoản{" "}
                                <strong>{order.amount?.toLocaleString("vi-VN")}đ</strong>
                            </p>
                            <img className={styles.qrImage} src={order.qrUrl} alt="Mã VietQR thanh toán" />
                            <p className={styles.qrWaiting}>Đang chờ thanh toán...</p>
                            <button
                                className={`${styles.button} ${styles.secondary}`}
                                onClick={cancelOrder}
                            >
                                Huỷ
                            </button>
                        </div>
                    ) : (
                        <button
                            className={`${styles.button} ${styles.primary}`}
                            onClick={createSePayOrder}
                            disabled={creatingOrder}
                        >
                            {creatingOrder ? "Đang tạo mã QR..." : "Register"}
                        </button>
                    )}
                    {orderError && <p className={styles.error}>{orderError}</p>}
                </div>
            )}
        </>
    );
}
