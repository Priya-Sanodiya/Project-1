
import { render, screen, fireEvent } from "@testing-library/react";
import Home from "../app/page";

describe("ShopEase Homepage Tests", () => {
  test("renders ShopEase branding", () => {
    render(<Home />);

    expect(
      screen.getAllByText(/ShopEase/i).length
    ).toBeGreaterThan(0);
  });

  test("displays homepage heading", () => {
    render(<Home />);

    expect(
      screen.getByText(/Discover Your/i)
    ).toBeInTheDocument();
  });

  test("displays featured products", () => {
    render(<Home />);

    expect(
      screen.getByText("Wireless Headphones")
    ).toBeInTheDocument();

    expect(
      screen.getByText("Classic Sneakers")
    ).toBeInTheDocument();

    expect(
      screen.getByText("Smart Watch")
    ).toBeInTheDocument();
  });

  test("filters products by category", () => {
    render(<Home />);

    fireEvent.click(
      screen.getByRole("button", { name: "Electronics" })
    );

    expect(
      screen.getByText("Wireless Headphones")
    ).toBeInTheDocument();

    expect(
      screen.queryByText("Classic Sneakers")
    ).not.toBeInTheDocument();
  });

  test("adds product to cart", () => {
    render(<Home />);

    expect(screen.getByText("🛒 Cart (0)")).toBeInTheDocument();

    fireEvent.click(
      screen.getAllByRole("button", {
        name: /Add to Cart/i,
      })[0]
    );

    expect(screen.getByText("🛒 Cart (1)")).toBeInTheDocument();
  });

  test("displays message when no products match search", () => {
    render(<Home />);

    fireEvent.change(
      screen.getByPlaceholderText("Search products..."),
      { target: { value: "UnknownProduct123" } }
    );

    expect(
      screen.getByText("No products found. Try another search.")
    ).toBeInTheDocument();
  });
});
