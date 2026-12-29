import AuthorApproval from "./components/pages/AuthorApproval";
import BookApproval from "./components/pages/BookApproval";
import CatalogEditor from "./components/pages/CatalogEditor";
import BestsellerAdmin from "./components/pages/BestsellerAdmin";
import ProfileApproval from "./components/pages/ProfileApproval";
import ReportsModeration from "./components/pages/ReportsModeration";
import AppToast from "./components/common/AppToast";
import AdminLayout from "./components/admin/AdminLayout";
import AdminDashboard from "./components/admin/AdminDashboard";
import CatalogImportPage from "./components/admin/CatalogImportPage";
import StoreLinksAdminPage from "./components/admin/StoreLinksAdminPage";
import UserManagementPage from "./components/admin/UserManagementPage";
import ApprovalsHub from "./components/admin/ApprovalsHub";
import EditorialShelvesAdmin from "./components/admin/EditorialShelvesAdmin";
import { Navigate, Routes, Route } from "react-router-dom";
import { Directory, AuthorForm, Database } from "./components/admin/Workspace";

export default function StaffRoutes({ onLogout }) {
  return <>
    <AppToast />
    <Routes>
      <Route path="/admin" element={<AdminLayout staff onLogout={onLogout} />}>
        <Route index element={<AdminDashboard />} />
        <Route path="books" element={<Directory key="books" />} />
        <Route path="books/new" element={<CatalogEditor key="new" />} />
        <Route path="books/:id" element={<CatalogEditor />} />
        <Route path="authors" element={<Directory key="authors" authors />} />
        <Route path="authors/:id" element={<AuthorForm />} />
        <Route path="database" element={<Database />} />
        <Route path="discover" element={<EditorialShelvesAdmin key="discover" area="DISCOVER" />} />
        <Route path="import" element={<CatalogImportPage />} />
        <Route path="bestsellers" element={<BestsellerAdmin />} />
        <Route path="shelves" element={<EditorialShelvesAdmin key="home" area="HOME" />} />
        <Route path="store-links" element={<StoreLinksAdminPage />} />
        <Route path="approvals" element={<ApprovalsHub />} />
        <Route path="approvals/books" element={<BookApproval />} />
        <Route path="approvals/authors" element={<AuthorApproval />} />
        <Route path="avatars" element={<ProfileApproval />} />
        <Route path="reports" element={<ReportsModeration />} />
        <Route path="users" element={<UserManagementPage />} />
      </Route>
      <Route path="*" element={<Navigate replace to="/admin" />} />
    </Routes>
  </>;
}
