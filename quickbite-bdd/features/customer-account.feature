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

  Scenario: Update account information and a saved address
    Given I am a signed-in customer with a previous order
    And the customer account is available
    When I open my account
    And I change my profile and saved address
    Then I see the saved changes and my read-only email

  Scenario: See the reason a review fails
    Given I am a signed-in customer with a previous order
    And an orderable sample restaurant is available
    And order review rejects the delivery area
    When I add 1 portion of "Pizza" to my cart
    And I open checkout
    And I select a saved delivery address
    And I review the order
    Then I see why the order cannot be reviewed

  Scenario: Add and remove an address
    Given I am a signed-in customer with a previous order
    And the customer account is available
    When I open my account
    And I add an address
    Then I can remove that address
