import { fireEvent, render, screen, waitFor } from "@testing-library/react";
import StaffApp from "./StaffApp";
import { getAdminDashboard, loginAccount, logout } from "./service/APIService";
import { getAuthToken } from "./utils/authSession";

jest.mock("./StaffRoutes", () => () => <div>Panel</div>);
jest.mock("./utils/authSession", () => ({ getAuthToken: jest.fn() }));
jest.mock("./service/APIService", () => ({
  getAdminDashboard: jest.fn(), loginAccount: jest.fn(), logout: jest.fn(),
  isAdminRole: role => role === "ADMIN",
}));

beforeEach(() => {
  jest.resetAllMocks();
  sessionStorage.clear();
});

test("a stored role cannot open the panel if the server denies access", async () => {
  sessionStorage.setItem("userRole", "ADMIN");
  getAuthToken.mockReturnValue("demo");
  getAdminDashboard.mockRejectedValue(new Error("Forbidden"));
  render(<StaffApp />);
  await waitFor(() => expect(logout).toHaveBeenCalled());
  expect(screen.queryByText("Panel")).toBeNull();
});

test.each(["USER", "ADMIN"])("login with %s", async role => {
  loginAccount.mockImplementation(() => {
    sessionStorage.setItem("userRole", role);
    getAuthToken.mockReturnValue("demo");
  });
  render(<StaffApp />);
  fireEvent.submit(screen.getByLabelText("Şifre").form);
  if (role === "ADMIN") {
    expect(await screen.findByText("Panel")).toBeInTheDocument();
    expect(getAdminDashboard).toHaveBeenCalled();
  } else {
    expect(await screen.findByRole("alert")).toBeInTheDocument();
    expect(getAdminDashboard).not.toHaveBeenCalled();
    expect(logout).toHaveBeenCalled();
  }
});
