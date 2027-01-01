import apiClient from "./apiClient";
class CategoryApi {
    static async getAllCategories() {
        const response = await apiClient.get('/categories');
        const json = response.data;
        return json;
    }

    static async createCategory(category) {
        const response = await apiClient.post('/categories', category);
        const json = response.data;
        return json;
    }

    static async updateCategory(id, category) {
        const response = await apiClient.put(`/categories/${id}`, category);
        const json = response.data;
        return json;
    }

    static async deleteCategory(id) {
        const response = await apiClient.delete(`/categories/${id}`);
        const json = response.data;
        return json;
    }
}
export default CategoryApi;