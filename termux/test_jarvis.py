import unittest
import jarvis


class JarvisCoreTests(unittest.TestCase):
    def test_calculator(self):
        self.assertEqual(jarvis.calculate("(12 * 8) / 3"), "32.0")

    def test_calculator_rejects_code(self):
        self.assertIn("Only basic arithmetic", jarvis.calculate("__import__('os').system('id')"))

    def test_calculator_divide_by_zero(self):
        self.assertIn("couldn't calculate", jarvis.calculate("1/0"))

    def test_help_is_available_offline(self):
        result, should_exit = jarvis.handle("help")
        self.assertIn("battery", result)
        self.assertFalse(should_exit)

    def test_exit(self):
        result, should_exit = jarvis.handle("exit")
        self.assertTrue(should_exit)
        self.assertIn("signing off", result.lower())


if __name__ == "__main__":
    unittest.main()
