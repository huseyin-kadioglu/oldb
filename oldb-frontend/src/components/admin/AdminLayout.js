import { NavLink, Outlet, useNavigate } from "react-router-dom";
import MenuBookIcon from "@mui/icons-material/MenuBook";
import DashboardOutlinedIcon from "@mui/icons-material/DashboardOutlined";
import AutoStoriesOutlinedIcon from "@mui/icons-material/AutoStoriesOutlined";
import GroupsOutlinedIcon from "@mui/icons-material/GroupsOutlined";
import DownloadOutlinedIcon from "@mui/icons-material/DownloadOutlined";
import StarOutlineIcon from "@mui/icons-material/StarOutline";
import ViewCarouselOutlinedIcon from "@mui/icons-material/ViewCarouselOutlined";
import LinkOutlinedIcon from "@mui/icons-material/LinkOutlined";
import HowToRegOutlinedIcon from "@mui/icons-material/HowToRegOutlined";
import AccountCircleOutlinedIcon from "@mui/icons-material/AccountCircleOutlined";
import FlagOutlinedIcon from "@mui/icons-material/FlagOutlined";
import ShieldOutlinedIcon from "@mui/icons-material/ShieldOutlined";
import ChevronRightIcon from "@mui/icons-material/ChevronRight";
import { isAdminRole } from "../../service/APIService";
import "./AdminLayout.css";

const CATALOG = [
  { to: "/admin", end: true, label: "Genel Bakış", icon: DashboardOutlinedIcon },
  { to: "/admin/books", label: "Kitaplar", icon: AutoStoriesOutlinedIcon },
  { to: "/admin/authors", label: "Yazarlar", icon: GroupsOutlinedIcon },
  { to: "/admin/import", label: "Katalog Import", icon: DownloadOutlinedIcon },
  { to: "/admin/bestsellers", label: "Çok Satanlar", icon: StarOutlineIcon },
  { to: "/admin/shelves", label: "Anasayfa vitrinleri", icon: ViewCarouselOutlinedIcon },
  { to: "/admin/store-links", label: "Mağaza Bağlantıları", icon: LinkOutlinedIcon },
];

const COMMUNITY = [
  { to: "/admin/approvals", label: "Kitap/Yazar Onayları", icon: HowToRegOutlinedIcon },
  { to: "/admin/avatars", label: "Avatar Onayları", icon: AccountCircleOutlinedIcon },
  { to: "/admin/reports", label: "Şikâyetler", icon: FlagOutlinedIcon },
  { to: "/admin/users", label: "Kullanıcı Yönetimi", icon: ShieldOutlinedIcon },
];

const AdminLayout = ({ staff = false, onLogout }) => {
  const navigate = useNavigate();
  const role = sessionStorage.getItem("userRole");
  const allowed = isAdminRole(role);

  if (!allowed) {
    return (
      <div className="admin-denied">
        <p>Bu panel yalnızca ADMIN içindir.</p>
        <button type="button" className="admin-btn" onClick={() => navigate("/")}>
          Ana sayfaya dön
        </button>
      </div>
    );
  }

  const renderItem = (item) => {
    const Icon = item.icon;
    return (
      <NavLink
        key={item.to}
        to={item.to}
        end={!!item.end}
        className={({ isActive }) => `admin-nav-item${isActive ? " is-active" : ""}`}
      >
        <span className="admin-nav-item-left">
          <Icon fontSize="small" sx={{ color: "#d4af37" }} />
          {item.label}
        </span>
        <ChevronRightIcon fontSize="small" sx={{ opacity: 0.45 }} />
      </NavLink>
    );
  };

  return (
    <div className="admin-shell">
      <aside className="admin-sidebar">
        <div className="admin-brand">
          <MenuBookIcon />
          OLDB Admin
        </div>
        <div className="admin-nav-group">
          <div className="admin-nav-label">Katalog</div>
          {CATALOG.map(renderItem)}
          {staff && renderItem({to: "/admin/discover", label: "Keşfet koleksiyonları", icon: ViewCarouselOutlinedIcon})}
        </div>
        <div className="admin-nav-group">
          <div className="admin-nav-label">Topluluk</div>
          {COMMUNITY.map(renderItem)}
        </div>
      {staff && <>
          {renderItem({to: "/admin/database", label: "Veritabanı", icon: ShieldOutlinedIcon})}
          <button className="admin-btn" onClick={onLogout}>Çıkış yap</button>
        </>}
      </aside>
      <main className="admin-main">
        <Outlet />
      </main>
    </div>
  );
};

export default AdminLayout;
