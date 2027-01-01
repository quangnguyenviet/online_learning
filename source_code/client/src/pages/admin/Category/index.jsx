import React, { useEffect, useState } from "react";
import { FaTags, FaPlus, FaEdit, FaTrash } from "react-icons/fa";
import "./Category.scss";
import CategoryApi from "@/service/apis/CategoryApi";
import { useError, ErrorDisplay } from "@/components/common/ErrorDisplay/ErrorDisplay";
import { useLoading } from "@/components/common/Loading/Loading";

const EMPTY_FORM = { id: null, name: "", description: "" };

export default function Category() {
    const [categories, setCategories] = useState([]);
    const [fetching, setFetching] = useState(true);
    const [modalMode, setModalMode] = useState(null); // "create" | "edit" | null
    const [form, setForm] = useState(EMPTY_FORM);
    const [deleteTarget, setDeleteTarget] = useState(null);

    const { showError, dismissError, errorMessage } = useError();
    const { LocalLoading, showLoading, hideLoading } = useLoading();

    const extractMessage = (error, fallback) => {
        return error?.response?.data?.message || fallback;
    };

    const fetchCategories = async () => {
        setFetching(true);
        try {
            const response = await CategoryApi.getAllCategories();
            setCategories(response.data || []);
        } catch (error) {
            showError("Không thể tải danh sách danh mục. Vui lòng thử lại sau.");
        } finally {
            setFetching(false);
        }
    };

    useEffect(() => {
        fetchCategories();
    }, []);

    const openCreateModal = () => {
        setForm(EMPTY_FORM);
        setModalMode("create");
    };

    const openEditModal = (category) => {
        setForm({ id: category.id, name: category.name, description: category.description || "" });
        setModalMode("edit");
    };

    const closeModal = () => {
        setModalMode(null);
        setForm(EMPTY_FORM);
    };

    const handleSubmit = async (e) => {
        e.preventDefault();
        if (!form.name.trim()) {
            showError("Vui lòng nhập tên danh mục.");
            return;
        }

        showLoading();
        try {
            if (modalMode === "create") {
                await CategoryApi.createCategory({ name: form.name.trim(), description: form.description.trim() });
            } else {
                await CategoryApi.updateCategory(form.id, { name: form.name.trim(), description: form.description.trim() });
            }
            closeModal();
            await fetchCategories();
        } catch (error) {
            showError(extractMessage(error, "Đã xảy ra lỗi khi lưu danh mục. Vui lòng thử lại sau."));
        } finally {
            hideLoading();
        }
    };

    const confirmDelete = async () => {
        if (!deleteTarget) return;
        showLoading();
        try {
            await CategoryApi.deleteCategory(deleteTarget.id);
            setDeleteTarget(null);
            await fetchCategories();
        } catch (error) {
            showError(extractMessage(error, "Không thể xoá danh mục này."));
        } finally {
            hideLoading();
        }
    };

    return (
        <div className="category-page">
            <ErrorDisplay errorMessage={errorMessage} onDismiss={dismissError} />
            <LocalLoading />

            <div className="category-header">
                <h2 className="page-title">
                    <FaTags /> Quản lý danh mục
                </h2>
                <button className="btn btn-primary" onClick={openCreateModal}>
                    <FaPlus /> Thêm danh mục
                </button>
            </div>

            <div className="table-responsive">
                <table className="styled-table">
                    <thead>
                        <tr>
                            <th>ID</th>
                            <th>Tên danh mục</th>
                            <th>Mô tả</th>
                            <th>Thao tác</th>
                        </tr>
                    </thead>
                    <tbody>
                        {fetching ? (
                            <tr>
                                <td colSpan={4} className="empty-row">Đang tải dữ liệu...</td>
                            </tr>
                        ) : categories.length === 0 ? (
                            <tr>
                                <td colSpan={4} className="empty-row">Chưa có danh mục nào.</td>
                            </tr>
                        ) : (
                            categories.map((category) => (
                                <tr key={category.id}>
                                    <td>{category.id}</td>
                                    <td>{category.name}</td>
                                    <td>{category.description || "-"}</td>
                                    <td>
                                        <button className="btn btn-info" onClick={() => openEditModal(category)}>
                                            <FaEdit /> Sửa
                                        </button>
                                        <button className="btn btn-danger" onClick={() => setDeleteTarget(category)}>
                                            <FaTrash /> Xoá
                                        </button>
                                    </td>
                                </tr>
                            ))
                        )}
                    </tbody>
                </table>
            </div>

            {modalMode && (
                <div className="category-modal-backdrop" onClick={closeModal}>
                    <div className="category-modal" onClick={(e) => e.stopPropagation()}>
                        <h3>{modalMode === "create" ? "Thêm danh mục" : "Sửa danh mục"}</h3>
                        <form onSubmit={handleSubmit}>
                            <label>
                                Tên danh mục
                                <input
                                    type="text"
                                    value={form.name}
                                    onChange={(e) => setForm((prev) => ({ ...prev, name: e.target.value }))}
                                    placeholder="ví dụ: Lập trình Web"
                                    autoFocus
                                />
                            </label>
                            <label>
                                Mô tả
                                <textarea
                                    rows={3}
                                    value={form.description}
                                    onChange={(e) => setForm((prev) => ({ ...prev, description: e.target.value }))}
                                    placeholder="Mô tả ngắn cho danh mục (tuỳ chọn)"
                                />
                            </label>
                            <div className="category-modal-actions">
                                <button type="button" className="btn" onClick={closeModal}>Huỷ</button>
                                <button type="submit" className="btn btn-primary">Lưu</button>
                            </div>
                        </form>
                    </div>
                </div>
            )}

            {deleteTarget && (
                <div className="category-modal-backdrop" onClick={() => setDeleteTarget(null)}>
                    <div className="category-modal" onClick={(e) => e.stopPropagation()}>
                        <h3>Xoá danh mục</h3>
                        <p>Bạn có chắc muốn xoá danh mục <b>{deleteTarget.name}</b>? Hành động này không thể hoàn tác.</p>
                        <div className="category-modal-actions">
                            <button className="btn" onClick={() => setDeleteTarget(null)}>Huỷ</button>
                            <button className="btn btn-danger" onClick={confirmDelete}>Xoá</button>
                        </div>
                    </div>
                </div>
            )}
        </div>
    );
}
