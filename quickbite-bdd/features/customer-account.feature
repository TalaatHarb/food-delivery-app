Feature: Customer account
  Customers can find their orders and reuse delivery addresses.

  Scenario: Find the sign-in control
    When I visit the home page as a guest
    Then I can sign in from the header

  Scenario: Review my previous orders
    Given I am a signed-in customer with a previous order
    When I open my orders
    Then I see the order status and can open its details

  Scenario: Reuse an address from a previous order
    Given I am a signed-in customer with a previous order
    And an orderable sample restaurant is available
    When I add 1 portion of "Pizza" to my cart
    And I open checkout
    And I select a saved delivery address
    Then the saved address fills the checkout form

  Scenario: Retry a failed order history request
    Given I am a signed-in customer with a previous order
    And order history is temporarily unavailable
    When I open my orders
    Then I can retry loading my orders
