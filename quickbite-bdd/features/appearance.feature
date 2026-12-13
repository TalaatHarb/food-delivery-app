Feature: Appearance preference
  Visitors can choose a theme or follow their device setting.

  Scenario: A chosen theme persists and can be reset to the device setting
    Given I open the QuickBite home page
    Then the theme follows the light device setting
    When I choose the dark theme
    Then the application uses the dark theme
    When I reload the page
    Then the application uses the dark theme
    When I choose the system theme
    Then the theme follows the light device setting
