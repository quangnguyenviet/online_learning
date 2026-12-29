import { use, useEffect, useState } from "react";
import GoToCourseBtn from "../../../../components/GoToCourseBtn";
import ZalopayApi from "@/service/apis/ZalopayApi";
import { useNavigate } from "react-router-dom";
import RegisterApi from "@/service/apis/RegisterApi";
import styles from "./RegisterBtn.module.scss";

export default function RegisterBtn(props) {
    const [loading, setLoading] = useState(false);
    const [isRegistered, setIsRegistered] = useState(false); // state kiểm tra đăng ký
    const [orderError, setOrderError] = useState("");
    const [creatingOrder, setCreatingOrder] = useState(false);
    const nav = useNavigate();

    const { course } = props;

    const createZaloPayOrder = async () => {
        if (!course?.id || creatingOrder) return;

        setOrderError("");
        setCreatingOrder(true);
        try {
            const { data } = await ZalopayApi.createOrder(course.id);
            if (!data?.order_url) {
                throw new Error("Không nhận được đường dẫn thanh toán từ ZaloPay.");
            }
            window.location.href = data.order_url;
        } catch (error) {
            console.error("Error creating ZaloPay order:", error);
            if (error?.response?.status === 401 || error?.response?.status === 403) {
                setOrderError("Bạn cần đăng nhập để đăng ký khóa học.");
            } else {
                setOrderError(
                    error?.response?.data?.message ||
                    "Không thể tạo đơn thanh toán. Vui lòng thử lại sau."
                );
            }
            setCreatingOrder(false);
        }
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

    return (
        <>
            {loading ? (
                <h1>Loading...</h1>
            ) : (
                <div className={styles.actions}>
                    {isRegistered ? (
                        // <GoToCourseBtn course={course} />
                        <button className={`${styles.button} ${styles.secondary}`}>Go to Course</button>
                    ) : (
                        <button
                            className={`${styles.button} ${styles.primary}`}
                            onClick={createZaloPayOrder}
                            disabled={creatingOrder}
                        >
                            {creatingOrder ? "Đang chuyển sang trang thanh toán..." : "Register"}
                        </button>
                    )}
                    {orderError && <p className={styles.error}>{orderError}</p>}
                </div>
            )}
        </>
    );
}
