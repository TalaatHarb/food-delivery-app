Feature: Cart and checkout
  Guests can prepare a cart, while placing an order requires customer sign-in.

  Scenario: Add menu items to a guest cart
    Given an orderable sample restaurant is available
    When I add 2 portions of "Pizza" to my cart
    Then my cart contains 2 portions and shows the item subtotal

  Scenario: Keep a guest cart when checkout requires sign-in
    Given an orderable sample restaurant is available
    When I add 1 portion of "Pizza" to my cart
    And I open checkout as a guest
    Then I am asked to sign in before placing the order
    And my cart is still available
