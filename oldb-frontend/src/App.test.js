import { render, screen, fireEvent, waitFor } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import StaffRoutes from "./StaffRoutes";
import { getBooks, getAuthors, listEditorialShelves, createCatalogAuthor, updateCatalogAuthor, getCatalogAuthor } from "./service/APIService";

jest.mock("./service/APIService", () => ({
  listEditorialShelves: jest.fn(), getCatalogAuthor: jest.fn(),
  createCatalogAuthor: jest.fn(), updateCatalogAuthor: jest.fn(),
  getBooks: jest.fn(), getAuthors: jest.fn(),
  isAdminRole: role => role === "ADMIN",
}));

test.each(["books", "authors"])("opens the %s directory", async path => {
  sessionStorage.setItem("userRole", "ADMIN");
  getBooks.mockResolvedValue({books: [{ id: 33, title: "Timsah" }]});
  getAuthors.mockResolvedValue([{ id: 33, name: "Dostoyevski" }]);
  render(<MemoryRouter initialEntries={["/admin/" + path]}><StaffRoutes /></MemoryRouter>);
  const name = await screen.findByText(path === "books" ? "Timsah" : "Dostoyevski");
  expect(name.closest("a")).toHaveAttribute("href", "/admin/" + path + "/33");
  sessionStorage.clear();
});

test.each([["shelves", "HOME", "DISCOVER"], ["discover", "DISCOVER", "HOME"]])(
  "%s shows shared shelves and defaults to its own area", async (path, area, other) => {
    sessionStorage.setItem("userRole", "ADMIN");
    listEditorialShelves.mockResolvedValue({items: [area, other, "BOTH"].map((placement, id) =>
      ({id, title: placement, placement}))});
    render(<MemoryRouter initialEntries={["/admin/" + path]}><StaffRoutes /></MemoryRouter>);
    expect(await screen.findByText("BOTH")).toBeInTheDocument();
    expect(screen.getByText(area)).toBeInTheDocument();
    expect(screen.queryByText(other)).toBeNull();
    expect(screen.getByRole("combobox")).toHaveValue(area);
    sessionStorage.clear();
  }
);

test.each(["new", "7"])("saves author %s", async id => {
  sessionStorage.setItem("userRole", "ADMIN");
  getAuthors.mockResolvedValue([]);
  getCatalogAuthor.mockResolvedValue({name: "Eski"});
  render(<MemoryRouter initialEntries={["/admin/authors/" + id]}><StaffRoutes /></MemoryRouter>);
  fireEvent.change(await screen.findByLabelText("Ad soyad"), {target: {value: "Sabahattin Ali"}});
  fireEvent.click(screen.getByText("Kaydet"));
  const fields = expect.objectContaining({name: "Sabahattin Ali"});
  await waitFor(() => id === "new"
    ? expect(createCatalogAuthor).toHaveBeenCalledWith(fields)
    : expect(updateCatalogAuthor).toHaveBeenCalledWith("7", fields));
  sessionStorage.clear();
});
