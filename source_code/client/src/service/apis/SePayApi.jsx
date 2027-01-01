import apiClient from "./apiClient";

class SePayApi {
    static async createOrder(courseId) {
        const response = await apiClient.post('/sepay/create-order?courseId=' + courseId);
        const json = response.data;
        return json;
    }

    static async getStatus(orderCode) {
        const response = await apiClient.get('/sepay/status/' + orderCode);
        const json = response.data;
        return json;
    }
}

export default SePayApi;
