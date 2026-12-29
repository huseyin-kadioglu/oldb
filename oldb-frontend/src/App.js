import { Navigate, Route, Routes, useLocation, useNavigate, useParams } from "react-router-dom";
import React, { useCallback, useEffect, useState } from "react";

import "./App.css";
import { getBooks, logout } from "./service/APIService";
import Content from "./components/content/Content";
import NavigationBar from "./components/navbar/NavigationBar";
import ProfilePage from "./components/profile/ProfilPage";
import Books from "./components/books/Books";
import BookFilter from "./components/common/BookFilter";
import SelectedBookDialog from "./components/common/SelectedBookDialog";
import Author from "./components/author/Author";
import BookSummaryView from "./components/view/BookSummaryView";
import BooksPublishYear from "./components/books/BooksPublishYear";
import Activies from "./components/content/Activities";
import AuthorContributeForm from "./components/author/AuthorContributeForm";
import AuthorApproval from "./components/pages/AuthorApproval";
import BookApproval from "./components/pages/BookApproval";
import CatalogEditor from "./components/pages/CatalogEditor";
import BestsellerAdmin from "./components/pages/BestsellerAdmin";
import ProfileApproval from "./components/pages/ProfileApproval";
import ReportsModeration from "./components/pages/ReportsModeration";
import BookContributeForm from "./components/pages/BookContributeForm";
import SettingsView from "./components/profile/SettingsView";
import ProfileListPage from "./components/profile/ProfileListPage";
import SearchView from "./components/pages/SearchView";
import DiscoverPage from "./components/pages/DiscoverPage";
import BadgesPage from "./components/pages/BadgesPage";
import ErrorDialog from "./components/common/ErrorDialog";
import GenericMessageDialog from "./components/common/GenericMessageDialog";
import AppToast from "./components/common/AppToast";
import AdminLayout from "./components/admin/AdminLayout";
import AdminDashboard from "./components/admin/AdminDashboard";
import CatalogImportPage from "./components/admin/CatalogImportPage";
import StoreLinksAdminPage from "./components/admin/StoreLinksAdminPage";
import UserManagementPage from "./components/admin/UserManagementPage";
import ApprovalsHub from "./components/admin/ApprovalsHub";
import EditorialShelvesAdmin from "./components/admin/EditorialShelvesAdmin";
import { getAuthToken, hydrateAuth, renewSession } from "./utils/authSession";

const needsCatalogPath = (path) =>
  path.startsWith("/books") ||
  path.startsWith("/search") ||
  path.startsWith("/book/") ||
  path.startsWith("/profile/");

const RedirectCatalogBook = () => {
  const { id } = useParams();
  return <Navigate to={`/admin/books/${id}`} replace />;
};

const App = () => {
  const location = useLocation();
  const navigate = useNavigate();
  const [activityDialog, setActivityDialog] = useState(false);
  const [selectedBookDialog, setSelectedBookDialog] = useState(null);
  const [books, setBooks] = useState([]);
  const [booksLoaded, setBooksLoaded] = useState(false);
  const [booksLoading, setBooksLoading] = useState(false);
  const [error, setError] = useState(null);
  const [successDialogOpen, setSuccessDialogOpen] = useState(null);
  const [token, setToken] = useState(() => hydrateAuth());

  useEffect(() => {
    const syncAuth = async () => {
      await renewSession();
      setToken(getAuthToken());
    };
    window.addEventListener("oldb:logout", syncAuth);
    window.addEventListener("oldb:session-expired", syncAuth);
    document.addEventListener("visibilitychange", syncAuth);
    const timer = window.setInterval(syncAuth, 60_000);
    return () => {
      window.removeEventListener("oldb:logout", syncAuth);
      window.removeEventListener("oldb:session-expired", syncAuth);
      document.removeEventListener("visibilitychange", syncAuth);
      window.clearInterval(timer);
    };
  }, []);

  const handleLogout = () => {
    logout();
  };

  const handleToken = (nextToken) => {
    setToken(nextToken);
    sessionStorage.setItem("token", nextToken);
    if (String(sessionStorage.getItem("userRole") || "").toUpperCase() === "ADMIN") {
      navigate("/admin");
    }
  };

  const handleDialog = (state) => {
    setActivityDialog(state);
  };

  const selectedBookHandler = (data) => {
    setActivityDialog(false);
    setSelectedBookDialog(data);
  };

  const ensureBooks = useCallback(async () => {
    if (booksLoaded || booksLoading) return;
    setBooksLoading(true);
    try {
      const data = await getBooks();
      setBooks(data?.books || []);
      setBooksLoaded(true);
    } catch (err) {
      setError("Kitaplar yüklenirken bir hata oluştu.");
    } finally {
      setBooksLoading(false);
    }
  }, [booksLoaded, booksLoading]);

  useEffect(() => {
    if (needsCatalogPath(location.pathname)) {
      ensureBooks();
    }
  }, [location.pathname, ensureBooks]);

  useEffect(() => {
    if (activityDialog) {
      ensureBooks();
    }
  }, [activityDialog, ensureBooks]);

  return (
    <div className="App">
      <NavigationBar
        handleDialog={handleDialog}
        token={token}
        onLogout={handleLogout}
        handleToken={handleToken}
        setSuccessDialogOpen={setSuccessDialogOpen}
      />

      <div className="app-content">
        <Routes>
          <Route path="/" element={<Content token={token} />} />
          <Route path="/profile/:username" element={<ProfilePage books={books} />} />
          <Route path="/profile/:username/list/:listType" element={<ProfileListPage />} />
          <Route path="/books" element={<Books books={books} />} />
          <Route path="/settings" element={<SettingsView />} />
          <Route path="/badges" element={<BadgesPage />} />
          <Route path="/activities" element={<Activies />} />
          <Route path="/books/year/:publishYear" element={<BooksPublishYear />} />
          <Route path="/search/:searchTerm" element={<SearchView books={books} />} />
          <Route path="/discover" element={<DiscoverPage />} />
          <Route path="/book/:bookId" element={<BookSummaryView books={books} token={token} />} />
          <Route path="/author/:authorId" element={<Author />} />
          <Route path="/addAuthor" element={<AuthorContributeForm />} />
          <Route path="/bookContribute" element={<BookContributeForm />} />

          <Route path="/admin" element={<AdminLayout />}>
            <Route index element={<AdminDashboard />} />
            <Route path="books" element={<CatalogEditor />} />
            <Route path="books/:id" element={<CatalogEditor />} />
            <Route path="authors" element={<CatalogEditor />} />
            <Route path="import" element={<CatalogImportPage />} />
            <Route path="bestsellers" element={<BestsellerAdmin />} />
            <Route path="shelves" element={<EditorialShelvesAdmin />} />
            <Route path="store-links" element={<StoreLinksAdminPage />} />
            <Route path="approvals" element={<ApprovalsHub />} />
            <Route path="approvals/books" element={<BookApproval />} />
            <Route path="approvals/authors" element={<AuthorApproval />} />
            <Route path="avatars" element={<ProfileApproval />} />
            <Route path="reports" element={<ReportsModeration />} />
            <Route path="users" element={<UserManagementPage />} />
          </Route>

          {/* Legacy staff URLs → central admin panel */}
          <Route path="/catalogEditor" element={<Navigate to="/admin/books" replace />} />
          <Route path="/catalogEditor/books/:id" element={<RedirectCatalogBook />} />
          <Route path="/bestsellersAdmin" element={<Navigate to="/admin/bestsellers" replace />} />
          <Route path="/authorApproval" element={<Navigate to="/admin/approvals/authors" replace />} />
          <Route path="/bookApproval" element={<Navigate to="/admin/approvals/books" replace />} />
          <Route path="/profileApproval" element={<Navigate to="/admin/avatars" replace />} />
          <Route path="/reports" element={<Navigate to="/admin/reports" replace />} />
        </Routes>
      </div>

      {activityDialog && (
        <BookFilter
          open={activityDialog}
          handleDialog={handleDialog}
          selectedBookHandler={selectedBookHandler}
          data={books}
        />
      )}

      {selectedBookDialog && (
        <SelectedBookDialog
          open={selectedBookDialog}
          selectedBookHandler={selectedBookHandler}
          selectedBook={selectedBookDialog}
          data={books}
        />
      )}

      {error && (
        <ErrorDialog
          open={!!error}
          errorMessage={error}
          handleClose={() => setError(null)}
        />
      )}

      {successDialogOpen && (
        <GenericMessageDialog
          open={!!successDialogOpen}
          onClose={() => setSuccessDialogOpen(null)}
          title={
            typeof successDialogOpen === "object"
              ? successDialogOpen.title
              : "Aktivasyon Linki Gönderildi"
          }
          message={
            typeof successDialogOpen === "object"
              ? successDialogOpen.message
              : typeof successDialogOpen === "string"
                ? successDialogOpen
                : "Aktivasyon linki mail adresinize gönderilmiştir. Lütfen e-posta kutunuzu kontrol ederek hesabınızı aktifleştirin."
          }
        />
      )}

      <AppToast />
    </div>
  );
};

export default App;
