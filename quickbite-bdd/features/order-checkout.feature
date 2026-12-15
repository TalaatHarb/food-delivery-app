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

  Scenario: Adding an item gives immediate feedback
    Given an orderable sample restaurant is available
    When I add 1 portion of "Pizza" to my cart
    Then I see that 1 portion of "Pizza" is in my cart
    When I add 1 portion of "Pizza" to my cart
    Then I see that 2 portions of "Pizza" are in my cart

  Scenario: Adding an item at the quantity limit is not reported as a success
    Given an orderable sample restaurant is available
    And my cart already contains 99 portions of "Pizza"
    When I add 1 portion of "Pizza" to my cart
    Then I am told that the quantity limit for "Pizza" has been reached
